// Roteiro de verificação do cliente desktop (npm test).
//
// Sobe um servidor jWar REAL (o jar) numa porta livre, abre o app Electron de verdade com o
// Playwright e joga: página "Servidor" -> nome -> sala -> 2 bots -> partida (com eventos
// chegando por WebSocket). Depois confere que ele lembra o servidor, a entrada pelo IP da rede e o
// "Hospedar nesta máquina" (o app sobe o jar como processo filho e o mata ao fechar).
//
// Variáveis:
//   JWAR_TEST_SERVER_URL   usa um servidor que já está no ar (não sobe o jar)
//   JWAR_TEST_PORT         porta do servidor de teste (padrão 8092)
//   JWAR_TEST_HOST_PORT    primeira porta tentada pelo "Hospedar" (padrão 8093)
//   JWAR_TEST_SKIP_HOST=1  pula o cenário "Hospedar nesta máquina"
//   JWAR_TEST_APP          caminho de um jWar.exe empacotado (testa o instalável em vez do código-fonte)
//   JWAR_SHOTS_DIR         pasta dos screenshots (padrão docs/design/screenshots/desktop)
import { _electron as electron } from 'playwright';
import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import hostServer from '../main/hostServer.js';

const desktop = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repo = path.resolve(desktop, '..');
const shotsDir = path.resolve(process.env.JWAR_SHOTS_DIR || path.join(repo, 'docs', 'design', 'screenshots', 'desktop'));
const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'jwar-desktop-test-'));
const packagedExe = process.env.JWAR_TEST_APP ? path.resolve(process.env.JWAR_TEST_APP) : null;
const shotPrefix = packagedExe ? 'empacotado-' : '';
const DEAD_URL = 'http://localhost:8079'; // ninguém escuta aqui: força a tela "Servidor"

const results = [];
let serverChild = null;
const apps = new Set();

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const log = (...a) => console.log(...a);

function assert(cond, message) {
  if (!cond) throw new Error(message);
}

async function healthy(url, timeout = 1500) {
  try {
    return (await fetch(`${url}/api/health`, { signal: AbortSignal.timeout(timeout) })).ok;
  } catch {
    return false;
  }
}

function portFree(port) {
  return new Promise((resolve) => {
    const srv = net.createServer();
    srv.once('error', () => resolve(false));
    srv.once('listening', () => srv.close(() => resolve(true)));
    srv.listen(port, '0.0.0.0');
  });
}

async function freePort(first) {
  for (let p = first; p < first + 30; p++) if (await portFree(p)) return p;
  throw new Error(`sem porta livre a partir de ${first}`);
}

function findJar() {
  const dir = path.join(repo, 'jwar-server', 'jwarsv-sboot', 'build', 'libs');
  if (!fs.existsSync(dir)) return null;
  const jars = fs
    .readdirSync(dir)
    .filter((n) => /^jwarsv-sboot-.*\.jar$/.test(n) && !n.endsWith('-plain.jar'))
    .map((n) => path.join(dir, n))
    .sort((a, b) => fs.statSync(b).mtimeMs - fs.statSync(a).mtimeMs);
  return jars[0] ?? null;
}

async function startServer() {
  if (process.env.JWAR_TEST_SERVER_URL) {
    const url = process.env.JWAR_TEST_SERVER_URL.replace(/\/+$/, '');
    assert(await healthy(url, 4000), `JWAR_TEST_SERVER_URL=${url} não responde em /api/health`);
    return url;
  }
  const jar = findJar();
  assert(jar, 'jar do servidor não encontrado — rode "npm run build:server" (ou gradlew :jwarsv-sboot:bootJar em jwar-server)');
  const port = await freePort(Number(process.env.JWAR_TEST_PORT) || 8092);
  const url = `http://localhost:${port}`;
  const dataDir = path.join(tmpRoot, 'server-data');
  fs.mkdirSync(dataDir, { recursive: true });
  const out = fs.openSync(path.join(tmpRoot, 'server.log'), 'w');
  log(`[servidor] subindo ${path.basename(jar)} em ${url} ...`);
  serverChild = spawn('java', ['-jar', jar, `--server.port=${port}`], {
    cwd: tmpRoot,
    env: { ...process.env, ...hostServer.serverEnv(dataDir, url), APP_BOTS_ACTION_DELAY_MS: '300' },
    stdio: ['ignore', out, out],
    windowsHide: true,
  });
  let exited = false;
  serverChild.on('exit', () => (exited = true));
  const t0 = Date.now();
  while (Date.now() - t0 < 240_000) {
    if (exited) throw new Error(`o servidor de teste fechou sozinho — veja ${path.join(tmpRoot, 'server.log')}`);
    if (await healthy(url)) {
      log(`[servidor] no ar em ${Math.round((Date.now() - t0) / 1000)}s (pid ${serverChild.pid})`);
      return url;
    }
    await sleep(1000);
  }
  throw new Error('o servidor de teste não respondeu em 240s');
}

function killPid(child) {
  if (!child || child.exitCode !== null) return;
  try {
    child.kill();
  } catch {
    /* já morreu */
  }
  if (process.platform === 'win32' && child.pid) {
    spawnSync('taskkill', ['/PID', String(child.pid), '/T', '/F'], { stdio: 'ignore' });
  }
}

async function launch(name, env) {
  const userData = path.join(tmpRoot, `perfil-${name}`);
  const opts = {
    env: { ...process.env, JWAR_DESKTOP_USER_DATA: userData, ...env },
    timeout: 60_000,
  };
  delete opts.env.ELECTRON_RUN_AS_NODE;
  const app = packagedExe
    ? await electron.launch({ ...opts, executablePath: packagedExe, args: [] })
    : await electron.launch({ ...opts, args: ['.'], cwd: desktop });
  apps.add(app);
  // Links externos não devem abrir o navegador de verdade durante o teste: só registramos.
  await app.evaluate(({ shell }) => {
    globalThis.__opened = [];
    shell.openExternal = async (url) => {
      globalThis.__opened.push(url);
    };
  });
  const page = await app.firstWindow();
  const consoleErrors = [];
  page.on('console', (m) => m.type() === 'error' && consoleErrors.push(m.text()));
  page.on('pageerror', (e) => consoleErrors.push(`pageerror: ${e.message}`));
  await page.waitForLoadState('domcontentloaded');
  return { app, page, consoleErrors, userData };
}

async function close(app) {
  apps.delete(app);
  await app.close().catch(() => undefined);
}

async function shot(page, name) {
  fs.mkdirSync(shotsDir, { recursive: true });
  const file = path.join(shotsDir, `${shotPrefix}${name}.png`);
  await page.screenshot({ path: file });
  log(`   screenshot: ${file}`);
}

async function step(name, fn) {
  const t0 = Date.now();
  try {
    await fn();
    results.push({ name, ok: true });
    log(`OK   ${name} (${((Date.now() - t0) / 1000).toFixed(1)}s)`);
  } catch (err) {
    results.push({ name, ok: false, error: err.message });
    log(`FALHOU ${name}\n     ${err.message.split('\n').join('\n     ')}`);
    throw err;
  }
}

/** Troca localhost pelo IPv4 da rede local (se houver), mantendo a porta. */
function lanServerUrl(url) {
  const all = Object.entries(os.networkInterfaces()).flatMap(([name, list]) =>
    (list ?? []).filter((ni) => ni.family === 'IPv4' && !ni.internal).map((ni) => ({ name, address: ni.address })),
  );
  const pick = all.find((a) => /^192\.168\./.test(a.address)) ?? all.find((a) => /^10\./.test(a.address)) ?? all[0];
  return pick ? url.replace('localhost', pick.address) : url;
}

const uniq = () => Math.random().toString(36).slice(2, 7);

async function enterAsGuest(page, nick) {
  await page.getByTestId('guest-name').fill(nick);
  await page.getByTestId('guest-enter').click();
  await page.waitForURL(/\/lobby$/, { timeout: 15_000 });
}

async function createRoom(page, name) {
  await page.getByTestId('create-room').click();
  await page.getByTestId('room-name').fill(name);
  await page.getByTestId('room-create-submit').click();
  await page.waitForURL(/\/rooms\/[0-9a-f-]{36}$/, { timeout: 15_000 });
  await page.getByTestId('room-title').waitFor();
}

async function addBots(page, count) {
  for (let i = 0; i < count; i++) {
    await page.getByTestId('add-bot').click();
    await page.waitForFunction((n) => document.querySelectorAll('[data-testid="room-member"]').length === n, i + 2, { timeout: 15_000 });
  }
}

function watchSockets(page) {
  const frames = { received: 0, messages: 0, sockets: [] };
  page.on('websocket', (ws) => {
    frames.sockets.push(ws.url());
    ws.on('framereceived', (f) => {
      frames.received++;
      if (String(f.payload).startsWith('MESSAGE')) frames.messages++;
    });
  });
  return frames;
}

async function waitSocket(frames, baseUrl) {
  const t0 = Date.now();
  while (frames.received === 0 && Date.now() - t0 < 15_000) await sleep(250);
  assert(frames.sockets.includes(`${baseUrl.replace(/^http/, 'ws')}/ws`), `sockets: ${frames.sockets.join(', ') || 'nenhum'}`);
  assert(frames.received > 0, 'nenhum frame recebido pelo WebSocket');
}

const clickMenu = (app, id) => app.evaluate(({ Menu }, item) => Menu.getApplicationMenu().getMenuItemById(item).click(), id);
const SERVER_PAGE = /^app:\/\/jwar\/__desktop\/servidor\.html$/;

// -------------------------------------------------------------------------------------
async function scenarioPlay(serverUrl) {
  log('\n== Cenário 1: servidor fora do ar -> página Servidor -> partida com bots ==');
  const { app, page, consoleErrors } = await launch('jogo', { JWAR_SERVER_URL: DEAD_URL });
  const frames = watchSockets(page);
  try {
    await step('servidor fora do ar: página Servidor com o motivo e o endereço', async () => {
      await page.waitForURL(SERVER_PAGE, { timeout: 15_000 });
      await page.getByTestId('server-problem').waitFor({ state: 'visible' });
      assert((await page.locator('input[name="serverUrl"]').inputValue()) === DEAD_URL, 'endereço não veio preenchido');
      await shot(page, '01-servidor');
    });

    await step('janela isolada do Node', async () => {
      const prefs = await app.evaluate(({ BrowserWindow }) => {
        const w = BrowserWindow.getAllWindows()[0];
        const p = w.webContents.getLastWebPreferences();
        return { ci: p.contextIsolation, ni: p.nodeIntegration, sandbox: p.sandbox, min: w.getMinimumSize(), title: w.getTitle() };
      });
      assert(prefs.ci === true && prefs.ni === false && prefs.sandbox === true, JSON.stringify(prefs));
      assert(prefs.min[0] >= 800 && /^jWar/.test(prefs.title), JSON.stringify(prefs));
    });

    await step('conectar em servidor que não responde: avisa e continua na página', async () => {
      await page.getByRole('button', { name: 'Conectar' }).click();
      await page.getByText(/Nenhum servidor jWar respondeu/).waitFor({ timeout: 15_000 });
    });

    await step('informa o servidor real e a tela de entrada abre direto dele', async () => {
      await page.locator('input[name="serverUrl"]').fill(serverUrl);
      await page.getByRole('button', { name: 'Conectar' }).click();
      await page.getByTestId('guest-name').waitFor({ timeout: 15_000 });
      assert(page.url().startsWith(`${serverUrl}/`), `URL inesperada: ${page.url()}`);
      const leaked = await page.evaluate(() => [typeof window.require, typeof window.process, typeof window.jwarDesktop]);
      assert(leaked.every((t) => t === 'undefined'), `a tela do servidor recebeu API do app: ${leaked}`);
      await shot(page, '02-inicio');
    });

    await step('entra só com o nome e chega no lobby', async () => {
      await enterAsGuest(page, `Desk${uniq()}`);
      await page.getByTestId('create-room').waitFor();
      await shot(page, '03-lobby');
    });

    await step('cria uma sala com 2 bots', async () => {
      await createRoom(page, `Desktop ${uniq()}`);
      await addBots(page, 2);
      await shot(page, '04-sala');
    });

    await step('WebSocket STOMP conectado (sala)', () => waitSocket(frames, serverUrl));

    await step('inicia a partida e o tabuleiro aparece', async () => {
      await page.getByTestId('start-match').click();
      await page.waitForURL(/\/matches\/[0-9a-f-]{36}$/, { timeout: 20_000 });
      await page.getByTestId('board').waitFor({ timeout: 20_000 });
      await page.getByTestId('hud').waitFor();
      assert((await page.getByTestId('player-chip').count()) === 3, 'esperava 3 jogadores');
      await sleep(1500);
      await shot(page, '05-partida');
    });

    await step('a partida recebe eventos pelo WebSocket', async () => {
      const t0 = Date.now();
      while (frames.messages < 2 && Date.now() - t0 < 30_000) await sleep(500);
      assert(frames.messages >= 2, `só ${frames.messages} frame(s) MESSAGE recebido(s)`);
      await sleep(3000);
      await shot(page, '06-partida-andando');
    });

    await step('links e navegação para fora vão para o navegador do sistema', async () => {
      const before = page.url();
      const countBefore = await app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows().length);
      await page.evaluate(() => void window.open('https://example.com/jwar-janela'));
      await page.evaluate(() => void (window.location.href = 'https://example.com/jwar-navegar'));
      await sleep(700);
      const state = await app.evaluate(({ BrowserWindow }) => ({ n: BrowserWindow.getAllWindows().length, opened: globalThis.__opened }));
      assert(state.n === countBefore, 'window.open criou uma janela nova');
      for (const url of ['https://example.com/jwar-janela', 'https://example.com/jwar-navegar']) assert(state.opened.includes(url), `não abriu fora: ${url}`);
      assert(page.url() === before, `a janela saiu do jogo: ${page.url()}`);
    });

    await step('menu em PT-BR: "Trocar servidor" e "Voltar ao jogo"', async () => {
      const labels = await app.evaluate(({ Menu }) => {
        const flat = [];
        const walk = (items) => items.forEach((i) => { if (i.label) flat.push(i.label); if (i.submenu) walk(i.submenu.items); });
        walk(Menu.getApplicationMenu().items);
        return flat;
      });
      for (const wanted of ['Trocar servidor…', 'Hospedar nesta máquina…', 'Recarregar', 'Tela cheia', 'Aumentar zoom', 'Sobre o jWar', 'Sair']) {
        assert(labels.includes(wanted), `menu sem "${wanted}": ${labels.join(' | ')}`);
      }
      await clickMenu(app, 'change-server');
      await page.waitForURL(SERVER_PAGE, { timeout: 10_000 });
      await page.waitForFunction((v) => document.querySelector('input[name="serverUrl"]')?.value === v, serverUrl, { timeout: 8000 });
      await page.getByRole('button', { name: 'Voltar ao jogo' }).click();
      await page.getByTestId('create-room').waitFor({ timeout: 15_000 });
    });

    const relevant = consoleErrors.filter((e) => !/8079|ERR_CONNECTION_REFUSED|Failed to load resource/.test(e));
    results.push({ name: 'console sem erros inesperados', ok: relevant.length === 0, error: relevant.join(' | ') });
  } finally {
    await close(app);
  }
}

async function scenarioRemember(serverUrl) {
  log('\n== Cenário 2: reabrir lembra servidor e sessão; perfil novo entra pelo IP da rede ==');
  {
    const { app, page } = await launch('jogo', { JWAR_SERVER_URL: DEAD_URL });
    try {
      await step('reabrindo: servidor e sessão lembrados (vai direto para o lobby)', async () => {
        await page.getByTestId('create-room').waitFor({ timeout: 15_000 });
        assert(page.url().startsWith(`${serverUrl}/`), `abriu ${page.url()}`);
      });
    } finally {
      await close(app);
    }
  }
  // De propósito pelo IP da rede, não por localhost: é assim que se joga no servidor de um amigo.
  const lanUrl = lanServerUrl(serverUrl);
  {
    const { app, page } = await launch('rede', { JWAR_SERVER_URL: lanUrl });
    const frames = watchSockets(page);
    try {
      await step(`perfil novo com o endereço padrão ${lanUrl}: joga pela rede`, async () => {
        await page.getByTestId('guest-name').waitFor({ timeout: 15_000 });
        await enterAsGuest(page, `Rede${uniq()}`);
        await createRoom(page, `Rede ${uniq()}`);
        await addBots(page, 1);
        await waitSocket(frames, lanUrl);
      });
      await app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows()[0].setBounds({ x: 60, y: 40, width: 1180, height: 760 }));
      await sleep(900);
    } finally {
      await close(app);
    }
  }
  const { app } = await launch('rede', { JWAR_SERVER_URL: lanUrl });
  try {
    await step('janela reabre com o tamanho anterior', async () => {
      const b = await app.evaluate(({ BrowserWindow }) => BrowserWindow.getAllWindows()[0].getBounds());
      assert(b.width === 1180 && b.height === 760, JSON.stringify(b));
    });
  } finally {
    await close(app);
  }
}

async function scenarioHost() {
  log('\n== Cenário 3: "Hospedar nesta máquina" (o app sobe o servidor como processo filho) ==');
  const firstPort = await freePort(Number(process.env.JWAR_TEST_HOST_PORT) || 8193);
  const env = { JWAR_SERVER_URL: DEAD_URL, JWAR_HOST_PORT: String(firstPort) };
  const { app, page } = await launch('hospeda', env);
  let hostedUrl = null;
  try {
    await step('da página Servidor para "Hospedar nesta máquina"', async () => {
      await page.waitForURL(SERVER_PAGE, { timeout: 15_000 });
      await page.getByRole('button', { name: /Hospedar nesta máquina/ }).click();
      await page.waitForURL(/__desktop\/hospedar\.html$/, { timeout: 10_000 });
      await page.locator('#btn-start').waitFor({ state: 'visible' });
      await shot(page, '07-hospedar');
    });

    await step('sobe o servidor e mostra os endereços da rede', async () => {
      await page.locator('#btn-start').click();
      await page.getByTestId('host-ready').waitFor({ state: 'visible', timeout: 240_000 });
      const status = await page.evaluate(() => window.jwarDesktop.host.status());
      hostedUrl = status.url;
      assert(await healthy(hostedUrl, 4000), 'health do servidor hospedado não responde');
      assert(status.dataDir.startsWith(path.join(tmpRoot, 'perfil-hospeda')), `dados fora do userData: ${status.dataDir}`);
      assert(fs.readdirSync(status.dataDir).some((f) => f.endsWith('.mv.db')), 'banco não foi gravado em arquivo');
      const lan = await page.getByTestId('host-lan').locator('code').allTextContents();
      assert(lan.every((u) => /^http:\/\/\d+\.\d+\.\d+\.\d+:\d+$/.test(u)), `endereços estranhos: ${lan}`);
      const html = await (await fetch(`${lan[0] ?? hostedUrl}/`)).text();
      assert(/<div id="root">/.test(html), 'o servidor hospedado não serviu o cliente web em /');
      await shot(page, '08-hospedar-pronto');
    });

    await step('servidor hospedado fechado para o resto: sem console do H2 nem token de teste', async () => {
      const h2 = await (await fetch(`${hostedUrl}/h2-console/`)).text();
      assert(!/H2 Console/i.test(h2), 'console do H2 está exposto');
      const res = await fetch(`${hostedUrl}/api/me`, { headers: { Authorization: 'Bearer dev:teste' } });
      assert(res.status === 401, `token de teste aceito: ${res.status}`);
    });

    await step('"Jogar agora" entra no servidor hospedado', async () => {
      await page.getByTestId('host-play').click();
      await page.getByTestId('guest-name').waitFor({ timeout: 20_000 });
      assert(page.url().startsWith(`${hostedUrl}/`), page.url());
      await enterAsGuest(page, `Host${uniq()}`);
    });
  } finally {
    await close(app);
  }
  await step('fechar o app mata o servidor hospedado', async () => {
    const t0 = Date.now();
    while (Date.now() - t0 < 15_000 && (await healthy(hostedUrl, 800))) await sleep(500);
    assert(!(await healthy(hostedUrl, 800)), 'o servidor hospedado continuou no ar depois de fechar o app');
  });
}

// -------------------------------------------------------------------------------------
let failed = false;
try {
  const serverUrl = await startServer();
  // independentes: servidores, portas e perfis diferentes
  const outcomes = await Promise.allSettled([
    scenarioPlay(serverUrl).then(() => scenarioRemember(serverUrl)),
    process.env.JWAR_TEST_SKIP_HOST ? null : scenarioHost(),
  ]);
  const broken = outcomes.find((o) => o.status === 'rejected');
  if (broken) throw broken.reason;
} catch (err) {
  failed = true;
  if (!results.some((r) => !r.ok)) console.error(err);
} finally {
  for (const app of [...apps]) await close(app);
  killPid(serverChild);
  await sleep(800);
  try {
    fs.rmSync(tmpRoot, { recursive: true, force: true, maxRetries: 10, retryDelay: 500 });
  } catch (err) {
    log(`(não consegui apagar ${tmpRoot}: ${err.message})`);
  }
}

const bad = results.filter((r) => !r.ok);
log(`\n${results.length - bad.length}/${results.length} verificações passaram.`);
for (const r of bad) log(`  FALHOU: ${r.name} — ${r.error}`);
process.exit(failed || bad.length ? 1 : 0);
