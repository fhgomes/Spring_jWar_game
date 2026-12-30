'use strict';
/**
 * jWar — cliente desktop (Electron).
 *
 * O jogo é a própria tela web servida pelo servidor jWar escolhido (na internet, na rede de casa
 * ou hospedado nesta máquina): atualizou o servidor, o desktop já abre a versão nova.
 * Só as páginas do app (escolher servidor, hospedar) vêm daqui, por `app://jwar/__desktop/`.
 */
const { app, BrowserWindow, Menu, clipboard, dialog, ipcMain, protocol, screen, session, shell } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const { HostServer, isHealthy } = require('./hostServer');

const APP_ORIGIN = 'app://jwar';
const HOST_PAGE_URL = `${APP_ORIGIN}/__desktop/hospedar.html`;
const SERVER_PAGE_URL = `${APP_ORIGIN}/__desktop/servidor.html`;
const PAGES_DIR = path.join(__dirname, 'pages');
const ICON = path.join(__dirname, '..', 'build', 'icon.png');
const LOCAL_URL = 'http://localhost:8080';
/** Endereço sugerido: variável de ambiente ou desktop/server.local.json (fora do git). Pode faltar. */
const DEFAULT_SERVER_URL = normalizeUrl(process.env.JWAR_SERVER_URL) || normalizeUrl(readJson(path.join(__dirname, '..', 'server.local.json')).serverUrl);
const MIN_WIDTH = 1024;
const MIN_HEIGHT = 680;

// Dados do usuário em outro lugar (testes automatizados / mais de um perfil).
if (process.env.JWAR_DESKTOP_USER_DATA) {
  app.setPath('userData', path.resolve(process.env.JWAR_DESKTOP_USER_DATA));
}
app.setName('jWar');
if (process.platform === 'win32') app.setAppUserModelId('br.com.bnuuy.jwar.desktop');

protocol.registerSchemesAsPrivileged([
  {
    scheme: 'app',
    privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true, stream: true },
  },
]);

/** @type {BrowserWindow | null} */
let win = null;
/** @type {HostServer | null} */
let host = null;
/** Servidor em uso (endereço base, sem barra no fim). @type {string | null} */
let serverUrl = null;
/** Motivo mostrado na página de servidor depois de uma falha. @type {string | null} */
let serverProblem = null;

function readJson(file) {
  try {
    return JSON.parse(fs.readFileSync(file, 'utf8')) || {};
  } catch {
    return {};
  }
}

function normalizeUrl(input) {
  if (!input) return null;
  let value = String(input).trim();
  if (!value) return null;
  if (!/^[a-z][a-z0-9+.-]*:\/\//i.test(value)) value = `http://${value}`;
  try {
    const url = new URL(value);
    if (!/^https?:$/.test(url.protocol)) return null;
    return `${url.protocol}//${url.host}${url.pathname.replace(/\/+$/, '').replace(/\/api$/, '')}`;
  } catch {
    return null;
  }
}

// ---------------------------------------------------------------------------------------
// Protocolo app://jwar/
// ---------------------------------------------------------------------------------------
const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.gif': 'image/gif',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
  '.mp3': 'audio/mpeg',
  '.ogg': 'audio/ogg',
  '.wav': 'audio/wav',
  '.webm': 'video/webm',
  '.mp4': 'video/mp4',
  '.txt': 'text/plain; charset=utf-8',
  '.map': 'application/json; charset=utf-8',
};

// Páginas do próprio app: nada de fora.
const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data: blob:",
  "font-src 'self' data:",
  "media-src 'self' data: blob:",
  "worker-src 'self' blob:",
  "connect-src 'self'",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join('; ');

function resolveInside(root, relative) {
  const file = path.normalize(path.join(root, relative));
  return file === root || file.startsWith(root + path.sep) ? file : null;
}

async function serveFile(file, status = 200) {
  const body = await fs.promises.readFile(file);
  const ext = path.extname(file).toLowerCase();
  const headers = {
    'content-type': MIME[ext] || 'application/octet-stream',
    'x-content-type-options': 'nosniff',
    'cache-control': 'no-cache',
  };
  if (ext === '.html') headers['content-security-policy'] = CSP;
  return new Response(body, { status, headers });
}

async function handleAppRequest(request) {
  let url;
  try {
    url = new URL(request.url);
  } catch {
    return new Response('URL inválida', { status: 400 });
  }
  if (url.host !== 'jwar' || !['GET', 'HEAD'].includes(request.method)) {
    return new Response('Não encontrado', { status: 404 });
  }
  let pathname;
  try {
    pathname = decodeURIComponent(url.pathname);
  } catch {
    return new Response('URL inválida', { status: 400 });
  }

  if (!pathname.startsWith('/__desktop/')) return new Response('Não encontrado', { status: 404 });
  const relative = pathname.slice('/__desktop/'.length);
  const file = relative === 'icon.png' ? ICON : resolveInside(PAGES_DIR, relative);
  if (!file) return new Response('Proibido', { status: 403 });
  try {
    return await serveFile(file);
  } catch {
    return new Response('Não encontrado', { status: 404, headers: { 'content-type': 'text/plain; charset=utf-8' } });
  }
}

// ---------------------------------------------------------------------------------------
// Servidor escolhido (guardado em settings.json)
// ---------------------------------------------------------------------------------------
const settingsFile = () => path.join(app.getPath('userData'), 'settings.json');

function saveServerUrl(url) {
  serverUrl = url;
  try {
    fs.writeFileSync(settingsFile(), JSON.stringify({ serverUrl: url }));
  } catch {
    /* sem disco: vale só para esta execução */
  }
}

// ---------------------------------------------------------------------------------------
// Estado da janela (tamanho / posição)
// ---------------------------------------------------------------------------------------
const stateFile = () => path.join(app.getPath('userData'), 'window-state.json');

function loadWindowState() {
  const fallback = { width: 1366, height: 860 };
  try {
    const s = JSON.parse(fs.readFileSync(stateFile(), 'utf8'));
    if (!Number.isFinite(s.width) || !Number.isFinite(s.height)) return fallback;
    const state = {
      width: Math.max(MIN_WIDTH, Math.round(s.width)),
      height: Math.max(MIN_HEIGHT, Math.round(s.height)),
      maximized: !!s.maximized,
    };
    if (Number.isFinite(s.x) && Number.isFinite(s.y)) {
      // só reaproveita a posição se ela ainda cair em algum monitor
      const visible = screen.getAllDisplays().some((d) => {
        const a = d.workArea;
        return s.x < a.x + a.width - 80 && s.x + state.width > a.x + 80 && s.y >= a.y - 10 && s.y < a.y + a.height - 80;
      });
      if (visible) {
        state.x = Math.round(s.x);
        state.y = Math.round(s.y);
      }
    }
    return state;
  } catch {
    return fallback;
  }
}

let saveTimer = null;
function saveWindowState() {
  if (!win || win.isDestroyed()) return;
  try {
    const bounds = win.getNormalBounds();
    fs.writeFileSync(stateFile(), JSON.stringify({ ...bounds, maximized: win.isMaximized() }));
  } catch {
    /* ignore */
  }
}
function scheduleSave() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(saveWindowState, 400);
}

// ---------------------------------------------------------------------------------------
// Janela
// ---------------------------------------------------------------------------------------
const isAppUrl = (url) => typeof url === 'string' && (url === APP_ORIGIN || url.startsWith(`${APP_ORIGIN}/`));
/** URL do jogo no servidor escolhido: mesma origem e dentro do caminho base (ex.: /jwar/). */
function isGameUrl(url) {
  if (!serverUrl) return false;
  try {
    const base = new URL(`${serverUrl}/`);
    const target = new URL(url);
    return target.origin === base.origin && `${target.pathname}/`.startsWith(base.pathname);
  } catch {
    return false;
  }
}
const isExternalUrl = (url) => /^(https?:|mailto:)/i.test(url || '');

function openExternal(url) {
  if (isExternalUrl(url)) void shell.openExternal(url);
}

function createWindow() {
  const state = loadWindowState();
  win = new BrowserWindow({
    width: state.width,
    height: state.height,
    x: state.x,
    y: state.y,
    minWidth: MIN_WIDTH,
    minHeight: MIN_HEIGHT,
    title: 'jWar',
    icon: ICON,
    backgroundColor: '#0A2030',
    show: false,
    autoHideMenuBar: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false,
      webviewTag: false,
      spellcheck: false,
      devTools: true,
    },
  });
  if (state.maximized) win.maximize();
  win.once('ready-to-show', () => win?.show());

  win.on('resize', scheduleSave);
  win.on('move', scheduleSave);
  win.on('close', saveWindowState);
  win.on('closed', () => {
    win = null;
  });
  // o SPA troca o <title> por tela; mantemos o nome do app na barra
  win.on('page-title-updated', (event, title) => {
    event.preventDefault();
    win?.setTitle(title && !/^jWar/i.test(title) ? `jWar — ${title}` : 'jWar');
  });

  const wc = win.webContents;
  // Navegação restrita ao app e ao servidor escolhido; links http(s) abrem no navegador do sistema.
  wc.setWindowOpenHandler(({ url }) => {
    openExternal(url);
    return { action: 'deny' };
  });
  const guard = (event, url) => {
    if (isAppUrl(url) || isGameUrl(url)) return;
    event.preventDefault();
    openExternal(url);
  };
  wc.on('will-navigate', guard);
  wc.on('will-redirect', guard);
  wc.on('will-attach-webview', (event) => event.preventDefault());
  wc.on('did-fail-load', (_e, code, description, url, isMainFrame) => {
    // -3 = navegação trocada por outra
    if (!isMainFrame || code === -3) return;
    if (isGameUrl(url)) showServerPage(`Não consegui abrir ${serverUrl} (${description}).`);
    else dialog.showErrorBox('jWar', `Não consegui abrir a tela (${description}).\n${url}`);
  });
  // O servidor respondeu, mas com erro (ex.: 502 do gateway com o jogo fora do ar).
  wc.on('did-navigate', (_e, url, status) => {
    if (isGameUrl(url) && status >= 500) showServerPage(`${serverUrl} respondeu com erro ${status}.`);
  });

  if (serverUrl) showGame();
  else showServerPage();
}

function showGame() {
  if (!win) return;
  if (!serverUrl) return showServerPage();
  // falha de carregamento é tratada em did-fail-load
  win.loadURL(`${serverUrl}/`).catch(() => undefined);
}

function showServerPage(problem = null) {
  if (!win) return;
  serverProblem = problem;
  win.loadURL(SERVER_PAGE_URL).catch(() => undefined);
}

// ---------------------------------------------------------------------------------------
// Servidor: escolha inicial, hospedagem
// ---------------------------------------------------------------------------------------
async function chooseInitialServer() {
  serverUrl = normalizeUrl(readJson(settingsFile()).serverUrl) || DEFAULT_SERVER_URL;
  if (!serverUrl && (await isHealthy(LOCAL_URL, 1500))) serverUrl = LOCAL_URL;
}

function showHostPage() {
  if (!win) return;
  void win.loadURL(HOST_PAGE_URL);
}

async function stopHosting() {
  if (!host?.isBusy()) return;
  const { response } = await dialog.showMessageBox(win, {
    type: 'question',
    buttons: ['Parar servidor', 'Cancelar'],
    defaultId: 1,
    cancelId: 1,
    title: 'jWar',
    message: 'Parar o servidor local?',
    detail: 'Quem estiver jogando neste servidor será desconectado.',
  });
  if (response === 0) await host.stop();
}

function showAbout() {
  const hosting = host?.isRunning() ? `\nServidor local: ${host.getStatus().url}` : '';
  void dialog.showMessageBox(win, {
    type: 'info',
    title: 'Sobre o jWar',
    message: `jWar ${app.getVersion()}`,
    detail:
      'O clássico jogo de estratégia War, online com seus amigos.\n\n' +
      `Electron ${process.versions.electron} · Chromium ${process.versions.chrome}${hosting}\n` +
      `Dados: ${app.getPath('userData')}`,
    buttons: ['OK'],
    icon: ICON,
  });
}

function buildMenu() {
  const hosting = !!host?.isBusy();
  const dev = !app.isPackaged || !!process.env.JWAR_DESKTOP_DEVTOOLS;
  const template = [
    {
      label: '&Jogo',
      submenu: [
        { id: 'change-server', label: 'Trocar servidor…', accelerator: 'CmdOrCtrl+L', click: () => showServerPage() },
        { id: 'host', label: hosting ? 'Servidor local (endereços para os amigos)…' : 'Hospedar nesta máquina…', accelerator: 'CmdOrCtrl+H', click: showHostPage },
        { id: 'host-stop', label: 'Parar servidor local', enabled: hosting, click: () => void stopHosting() },
        { type: 'separator' },
        { id: 'reload', label: 'Recarregar', accelerator: 'CmdOrCtrl+R', click: () => win?.webContents.reload() },
        { type: 'separator' },
        { id: 'quit', label: 'Sair', accelerator: process.platform === 'darwin' ? 'Cmd+Q' : 'Alt+F4', click: () => app.quit() },
      ],
    },
    {
      label: '&Exibir',
      submenu: [
        { id: 'fullscreen', label: 'Tela cheia', accelerator: process.platform === 'darwin' ? 'Ctrl+Cmd+F' : 'F11', click: () => win?.setFullScreen(!win.isFullScreen()) },
        { type: 'separator' },
        { label: 'Aumentar zoom', role: 'zoomIn', accelerator: 'CmdOrCtrl+=' },
        { label: 'Diminuir zoom', role: 'zoomOut' },
        { label: 'Tamanho normal', role: 'resetZoom' },
        ...(dev ? [{ type: 'separator' }, { label: 'Ferramentas de desenvolvedor', role: 'toggleDevTools' }] : []),
      ],
    },
    {
      label: '&Ajuda',
      submenu: [{ id: 'about', label: 'Sobre o jWar', click: showAbout }],
    },
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

function setupIpc() {
  const fromApp = (event) => isAppUrl(event.senderFrame?.url);
  const fromHostPage = (event) => (event.senderFrame?.url || '').startsWith(HOST_PAGE_URL);
  const fromServerPage = (event) => (event.senderFrame?.url || '').startsWith(SERVER_PAGE_URL);

  ipcMain.handle('jwar:server:info', (event) =>
    fromServerPage(event) ? { current: serverUrl, suggested: DEFAULT_SERVER_URL || LOCAL_URL, problem: serverProblem } : null,
  );
  ipcMain.handle('jwar:server:connect', async (event, input) => {
    if (!fromServerPage(event)) return null;
    const url = normalizeUrl(input);
    if (!url) return { ok: false, message: 'Endereço inválido. Exemplo: https://exemplo.com/jwar ou http://192.168.0.10:8080' };
    if (!(await isHealthy(url, 8000))) return { ok: false, message: `Nenhum servidor jWar respondeu em ${url}.` };
    saveServerUrl(url);
    showGame();
    return { ok: true };
  });
  ipcMain.handle('jwar:server:host', (event) => {
    if (fromServerPage(event)) showHostPage();
  });
  ipcMain.handle('jwar:host:status', (event) => (fromApp(event) ? host.getStatus() : null));
  ipcMain.handle('jwar:host:start', (event) => (fromHostPage(event) ? host.start() : null));
  ipcMain.handle('jwar:host:stop', async (event) => {
    if (!fromHostPage(event)) return null;
    await host.stop();
    return host.getStatus();
  });
  ipcMain.handle('jwar:play-on', (event, url) => {
    if (!fromHostPage(event)) return false;
    const status = host.getStatus();
    // só aceita o servidor que este app está hospedando
    if (status.state !== 'ready' || url !== status.url) return false;
    // não grava: ao reabrir o app este servidor não existe mais
    serverUrl = status.url;
    showGame();
    return true;
  });
  ipcMain.handle('jwar:back', (event) => {
    if (fromApp(event)) showGame();
    return true;
  });
  ipcMain.handle('jwar:copy', (event, text) => {
    if (!fromApp(event) || typeof text !== 'string' || text.length > 2000) return false;
    clipboard.writeText(text);
    return true;
  });
  ipcMain.handle('jwar:open-external', (event, url) => {
    if (!fromApp(event) || !/^https?:\/\//i.test(url)) return false;
    openExternal(url);
    return true;
  });
}

// ---------------------------------------------------------------------------------------
// Ciclo de vida
// ---------------------------------------------------------------------------------------
if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (!win) return;
    if (win.isMinimized()) win.restore();
    win.focus();
  });

  app.whenReady().then(async () => {
    protocol.handle('app', handleAppRequest);

    // Nenhuma permissão de navegador é necessária (o "copiar" usa a área de transferência).
    session.defaultSession.setPermissionRequestHandler((wc, permission, callback) => {
      const url = wc?.getURL();
      callback((isAppUrl(url) || isGameUrl(url)) && (permission === 'clipboard-sanitized-write' || permission === 'fullscreen'));
    });

    const jarDirs = [
      path.join(process.resourcesPath, 'server'),
      path.join(__dirname, '..', '..', 'jwar-server', 'jwarsv-sboot', 'build', 'libs'),
    ];
    host = new HostServer({
      userDataDir: app.getPath('userData'),
      jarDirs: app.isPackaged ? jarDirs.slice(0, 1) : jarDirs,
      firstPort: Number(process.env.JWAR_HOST_PORT) || undefined,
      onChange: (status) => {
        buildMenu();
        if (win && !win.isDestroyed()) win.webContents.send('jwar:host:status', status);
      },
    });

    setupIpc();
    buildMenu();
    await chooseInitialServer();
    createWindow();

    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) createWindow();
    });
  });

  app.on('web-contents-created', (_event, contents) => {
    contents.on('will-attach-webview', (event) => event.preventDefault());
  });

  app.on('window-all-closed', () => app.quit());

  // Ao fechar o app, o servidor local (processo filho) morre junto.
  app.on('before-quit', () => host?.stopSync());
  app.on('will-quit', () => host?.stopSync());
  process.on('exit', () => host?.stopSync());
}
