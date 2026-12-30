'use strict';
/**
 * "Hospedar nesta máquina": sobe o servidor jWar (jar do Spring Boot) como processo filho.
 *
 * Estados emitidos em `onChange`:
 *   idle | checking | missing (falta Java e/ou o jar) | starting | ready | failed | stopped
 */
const { spawn, execFile } = require('node:child_process');
const crypto = require('node:crypto');
const fs = require('node:fs');
const net = require('node:net');
const os = require('node:os');
const path = require('node:path');

const MIN_JAVA = 17;
const FIRST_PORT = 8080;
const PORT_TRIES = 20;
const START_TIMEOUT_MS = 240_000;

class HostServer {
  /**
   * @param {{ userDataDir: string, jarDirs: string[], onChange: (status: object) => void, firstPort?: number }} opts
   */
  constructor(opts) {
    this.opts = opts;
    this.child = null;
    this.logTail = [];
    this.status = { state: 'idle' };
    this.starting = null;
  }

  getStatus() {
    return { ...this.status, log: this.logTail.slice(-12) };
  }

  isRunning() {
    return !!this.child && this.status.state === 'ready';
  }

  isBusy() {
    return !!this.child;
  }

  set(status) {
    this.status = status;
    try {
      this.opts.onChange(this.getStatus());
    } catch {
      /* janela fechada */
    }
  }

  /** Sobe o servidor (ou devolve o estado atual, se já estiver no ar / subindo). */
  start() {
    if (this.child) return this.starting ?? Promise.resolve(this.getStatus());
    this.starting = this.doStart().finally(() => {
      this.starting = null;
    });
    return this.starting;
  }

  async doStart() {
    this.logTail = [];
    this.set({ state: 'checking' });

    const [java, jar] = await Promise.all([findJava(), Promise.resolve(findJar(this.opts.jarDirs))]);
    const problems = [];
    if (!jar) {
      problems.push({
        code: 'NO_JAR',
        title: 'O servidor do jogo não veio junto com este aplicativo.',
        detail:
          'Não encontrei o arquivo jwarsv-sboot-*.jar. Se você está rodando a partir do código-fonte, gere-o com ' +
          '"gradlew :jwarsv-sboot:bootJar" dentro de jwar-server (ou "npm run build:server" em desktop) e tente de novo. ' +
          'Procurei em: ' +
          this.opts.jarDirs.join(' ; '),
      });
    }
    if (!java.ok) {
      problems.push({
        code: 'NO_JAVA',
        title: java.found
          ? `O Java instalado é a versão ${java.version}; o servidor precisa do Java ${MIN_JAVA} ou mais novo.`
          : 'Não encontrei o Java nesta máquina.',
        detail:
          `Instale o Java ${MIN_JAVA} ou mais novo (por exemplo o Temurin, em https://adoptium.net) e abra o jWar de novo. ` +
          'O Java só é necessário para hospedar; para jogar em um servidor de outra pessoa não precisa.',
      });
    }
    if (problems.length) {
      this.set({ state: 'missing', problems });
      return this.getStatus();
    }

    const port = await findFreePort(this.opts.firstPort ?? FIRST_PORT, PORT_TRIES);
    if (!port) {
      this.set({
        state: 'failed',
        message: `Não achei uma porta livre entre ${FIRST_PORT} e ${FIRST_PORT + PORT_TRIES - 1}.`,
      });
      return this.getStatus();
    }

    const dataDir = path.join(this.opts.userDataDir, 'server-h2');
    fs.mkdirSync(dataDir, { recursive: true });
    const logFile = path.join(this.opts.userDataDir, 'server.log');
    let logStream = null;
    try {
      logStream = fs.createWriteStream(logFile, { flags: 'w' });
    } catch {
      /* sem log em arquivo */
    }

    const url = `http://localhost:${port}`;
    this.set({ state: 'starting', port, url, startedAt: Date.now() });

    const child = spawn(java.path, ['-jar', jar, `--server.port=${port}`], {
      cwd: this.opts.userDataDir,
      env: { ...process.env, ...serverEnv(dataDir, url) },
      windowsHide: true,
      stdio: ['ignore', 'pipe', 'pipe'],
    });
    this.child = child;

    const onData = (buf) => {
      logStream?.write(buf);
      for (const line of buf.toString('utf8').split(/\r?\n/)) {
        if (line.trim()) this.logTail.push(line.length > 300 ? `${line.slice(0, 300)}…` : line);
      }
      if (this.logTail.length > 60) this.logTail.splice(0, this.logTail.length - 60);
      if (this.status.state === 'starting') this.set(this.status);
    };
    child.stdout.on('data', onData);
    child.stderr.on('data', onData);

    let exited = false;
    let spawnError = null;
    child.on('error', (err) => {
      spawnError = err;
      exited = true;
    });
    child.on('exit', (code) => {
      exited = true;
      logStream?.end();
      if (this.child === child) {
        this.child = null;
        if (this.status.state === 'ready') {
          this.set({ state: 'stopped', message: `O servidor local parou (código ${code ?? '?'}).` });
        }
      }
    });

    const deadline = Date.now() + START_TIMEOUT_MS;
    while (Date.now() < deadline && !exited) {
      if (await isHealthy(url, 1500)) {
        this.set({ state: 'ready', port, url, lan: lanUrls(port), lanDetail: lanAddresses(port), pid: child.pid, logFile, dataDir });
        return this.getStatus();
      }
      await sleep(1000);
    }

    if (!exited) await this.stop();
    if (this.status.state !== 'stopped' || spawnError || exited) {
      this.child = null;
      this.set({
        state: 'failed',
        message: spawnError
          ? `Não consegui iniciar o Java: ${spawnError.message}`
          : exited
            ? 'O servidor fechou antes de ficar pronto. Veja o log abaixo.'
            : 'O servidor demorou demais para subir e foi encerrado.',
        logFile,
      });
    }
    return this.getStatus();
  }

  /** Encerra o processo filho (e a árvore dele, no Windows). */
  stop() {
    const child = this.child;
    if (!child) return Promise.resolve();
    this.child = null;
    return new Promise((resolve) => {
      const done = () => {
        if (this.status.state !== 'failed') this.set({ state: 'stopped', message: 'Servidor local encerrado.' });
        resolve();
      };
      if (child.exitCode !== null) return done();
      child.once('exit', done);
      killTree(child);
      setTimeout(done, 5000).unref();
    });
  }

  /** Encerramento síncrono, para o `quit` do app. */
  stopSync() {
    const child = this.child;
    this.child = null;
    if (child && child.exitCode === null) killTree(child);
  }
}

/** Assina as sessões dos convidados; fica guardado para elas valerem depois de reiniciar. */
function guestSecret(dataDir) {
  const file = path.join(dataDir, 'guest-secret');
  try {
    const saved = fs.readFileSync(file, 'utf8').trim();
    if (saved.length >= 32) return saved;
  } catch {
    /* primeira vez */
  }
  const secret = crypto.randomBytes(48).toString('hex');
  fs.writeFileSync(file, secret, { mode: 0o600 });
  return secret;
}

/** Perfil "dev" (H2) com banco em arquivo e login só por nome; o console do H2 fica desligado. */
function serverEnv(dataDir, url) {
  const db = path.join(dataDir, 'jwar').replace(/\\/g, '/');
  return {
    SPRING_PROFILES_ACTIVE: 'dev',
    SPRING_DATASOURCE_URL: `jdbc:h2:file:${db};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE`,
    SPRING_H2_CONSOLE_ENABLED: 'false',
    LOGGING_LEVEL_BR_COM_BNUUY_JWAR: 'INFO',
    APP_AUTH_MODE: 'guest',
    APP_AUTH_GUEST_SECRET: guestSecret(dataDir),
    APP_BASE_URL: url,
  };
}

function killTree(child) {
  try {
    child.kill();
  } catch {
    /* já morreu */
  }
  if (process.platform === 'win32' && child.pid) {
    try {
      spawn('taskkill', ['/PID', String(child.pid), '/T', '/F'], { windowsHide: true, stdio: 'ignore' }).on(
        'error',
        () => undefined,
      );
    } catch {
      /* ignore */
    }
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** GET <base>/api/health responde 2xx? */
async function isHealthy(baseUrl, timeoutMs = 1500) {
  try {
    const res = await fetch(`${baseUrl}/api/health`, { signal: AbortSignal.timeout(timeoutMs) });
    return res.ok;
  } catch {
    return false;
  }
}

/** O jar mais recente `jwarsv-sboot-*.jar` (ignora o `-plain`). */
function findJar(dirs) {
  let best = null;
  for (const dir of dirs) {
    let names;
    try {
      names = fs.readdirSync(dir);
    } catch {
      continue;
    }
    for (const name of names) {
      if (!/^jwarsv-sboot-.*\.jar$/i.test(name) || /-plain\.jar$/i.test(name)) continue;
      const file = path.join(dir, name);
      try {
        const stat = fs.statSync(file);
        if (stat.isFile() && (!best || stat.mtimeMs > best.mtimeMs)) best = { file, mtimeMs: stat.mtimeMs };
      } catch {
        /* ignore */
      }
    }
    if (best) break; // a primeira pasta que tiver um jar vence (empacotado > código-fonte)
  }
  return best?.file ?? null;
}

function javaVersion(exe) {
  return new Promise((resolve) => {
    execFile(exe, ['-version'], { windowsHide: true, timeout: 15_000 }, (err, stdout, stderr) => {
      if (err) return resolve(null);
      const m = /version "(\d+)(?:\.(\d+))?/.exec(`${stderr}\n${stdout}`);
      if (!m) return resolve(null);
      const major = m[1] === '1' ? Number(m[2] ?? 0) : Number(m[1]);
      resolve(major);
    });
  });
}

/** Procura um Java 17+ em JAVA_HOME e depois no PATH. */
async function findJava() {
  const exeName = process.platform === 'win32' ? 'java.exe' : 'java';
  const candidates = [];
  if (process.env.JAVA_HOME) candidates.push(path.join(process.env.JAVA_HOME, 'bin', exeName));
  candidates.push('java');
  let seen = null;
  for (const exe of candidates) {
    const version = await javaVersion(exe);
    if (version === null) continue;
    if (version >= MIN_JAVA) return { ok: true, found: true, path: exe, version };
    seen = version;
  }
  return { ok: false, found: seen !== null, version: seen };
}

function portFree(port) {
  return new Promise((resolve) => {
    const srv = net.createServer();
    srv.once('error', () => resolve(false));
    srv.once('listening', () => srv.close(() => resolve(true)));
    srv.listen(port, '0.0.0.0');
  });
}

async function findFreePort(first, tries) {
  for (let port = first; port < first + tries; port++) {
    if (await portFree(port)) return port;
  }
  return null;
}

/**
 * Endereços que os amigos na mesma rede usam para entrar pelo navegador.
 * Ordem: rede doméstica de verdade (Wi-Fi/Ethernet) primeiro; adaptadores virtuais e VPN por último.
 */
function lanAddresses(port) {
  const found = [];
  for (const [name, list] of Object.entries(os.networkInterfaces())) {
    for (const ni of list ?? []) {
      if (ni.family !== 'IPv4' || ni.internal || ni.address.startsWith('169.254.')) continue;
      const virtual = /vEthernet|WSL|Hyper-V|VirtualBox|VMware|docker|br-|veth|Tailscale|ZeroTier|Hamachi|VPN|TAP|tun|utun|Loopback/i.test(name);
      const [a, b] = ni.address.split('.').map(Number);
      const cgnat = a === 100 && b >= 64 && b <= 127; // Tailscale e afins
      let rank = a === 192 && b === 168 ? 0 : a === 10 ? 1 : a === 172 && b >= 16 && b <= 31 ? 2 : 3;
      if (virtual || cgnat) rank += 10;
      found.push({ url: `http://${ni.address}:${port}`, name, rank });
    }
  }
  found.sort((x, y) => x.rank - y.rank);
  const seen = new Set();
  return found.filter((f) => !seen.has(f.url) && seen.add(f.url)).map(({ url, name, rank }) => ({ url, name, main: rank < 10 }));
}

function lanUrls(port) {
  return lanAddresses(port).map((a) => a.url);
}

module.exports = { HostServer, serverEnv, isHealthy, lanUrls, lanAddresses, findJar, findJava, findFreePort };
