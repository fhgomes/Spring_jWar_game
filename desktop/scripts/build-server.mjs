// Regera o jar do servidor COM o cliente web atual dentro dele:
//   1. frontend: `npm run build`  -> jwar-server/jwarsv-sboot/src/main/resources/static/
//   2. jwar-server: `gradlew :jwarsv-sboot:bootJar`
// Pule o passo 1 com JWAR_SKIP_WEB_BUILD=1 (usa o static/ que já estiver lá).
import { spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const frontend = path.join(root, 'frontend');
const server = path.join(root, 'jwar-server');

function run(cmd, args, cwd, env = {}) {
  console.log(`> ${cmd} ${args.join(' ')}   (${cwd})`);
  const res = spawnSync(cmd, args, { cwd, env: { ...process.env, ...env }, stdio: 'inherit', shell: process.platform === 'win32' });
  if (res.status !== 0) process.exit(res.status ?? 1);
}

if (!process.env.JWAR_SKIP_WEB_BUILD) {
  if (!existsSync(path.join(frontend, 'node_modules'))) run('npm', ['ci', '--no-audit', '--no-fund'], frontend);
  // o servidor hospedado entra só com o nome e fica na raiz (specs/013-dev-playable/contract.md)
  run('npm', ['run', 'build'], frontend, { VITE_AUTH_MODE: 'guest', VITE_BASE_PATH: '/' });
}
// caminho completo: o cmd pode estar configurado para não procurar executáveis na pasta atual
run(process.platform === 'win32' ? `"${path.join(server, 'gradlew.bat')}"` : './gradlew', [':jwarsv-sboot:bootJar'], server);
console.log('\nOK: jar em jwar-server/jwarsv-sboot/build/libs/');
