# jWar — cliente desktop (Electron)

Janela nativa que abre o jogo direto do servidor jWar escolhido: na internet, na rede de casa ou
**hospedado nesta máquina**. A tela vem do servidor, então atualizar o servidor já atualiza o que o
desktop mostra; só é preciso gerar o app de novo quando muda algo em `desktop/` ou para levar um
servidor mais novo no "Hospedar".

Precisa de Node 20+. Para "Hospedar nesta máquina", também de Java 17+.

## Comandos (dentro de `desktop/`)

```bash
npm install
npm run build:server  # frontend (modo guest) -> static/ e gradlew :jwarsv-sboot:bootJar
npm start             # abre o app em modo dev
npm test              # roteiro real: sobe o servidor, abre o app, joga com bots, hospeda
npm run dist          # instalador + portátil para Windows em desktop/dist/
npm run release       # tudo: build:server + test + dist
```

O `build:server` usa o Gradle do projeto (8.3): rode com `JAVA_HOME` num JDK 17.

Saída: `dist/jWar-Setup-<versão>.exe` (instalador por usuário), `dist/jWar-Portable-<versão>.exe` e
`dist/win-unpacked/jWar.exe`. Sem assinatura de código: o SmartScreen pode avisar na primeira execução.

## Como o app escolhe o servidor

1. O último endereço usado (`%APPDATA%\jWar\settings.json`).
2. O endereço padrão: variável `JWAR_SERVER_URL` ou `desktop/server.local.json`, lido também no
   empacotamento e fora do git porque o repositório é público: `{ "serverUrl": "https://exemplo.com/jwar" }`.
3. `http://localhost:8080`, se responder. Senão, abre a página **Servidor**.

Para trocar: menu **Jogo → Trocar servidor…** (Ctrl+L).

## Hospedar nesta máquina

Menu **Jogo → Hospedar nesta máquina…** (Ctrl+H). O app sobe o jar do servidor como processo filho
(porta 8080 ou a próxima livre, dados em `%APPDATA%\jWar\server-h2`, log em `%APPDATA%\jWar\server.log`),
espera o `/api/health`, mostra os endereços para os amigos entrarem **pelo navegador**
(ex.: `http://192.168.0.10:8080`) e conecta o próprio app nele. Fechar o app encerra o servidor.

O jar vai dentro do instalável (`resources/server/`), copiado de
`jwar-server/jwarsv-sboot/build/libs/` na hora do `npm run dist`. Sem jar ou sem Java 17+, a tela
explica o que falta. Se os amigos não conseguirem conectar, libere o Java no firewall do Windows
(redes privadas).

## Estrutura

| Caminho | O que é |
|---|---|
| `main/main.js` | processo principal: janela, menu, escolha do servidor, navegação restrita a ele |
| `main/preload.js` | API mínima, só para as páginas do app; a tela do jogo não recebe nada |
| `main/hostServer.js` | "Hospedar nesta máquina": acha Java/jar/porta, sobe e mata o servidor |
| `main/pages/` | páginas "Servidor" e "Hospedar nesta máquina" |
| `scripts/build-server.mjs` | gera o jar com o cliente web dentro |
| `test/e2e.mjs` | o roteiro do `npm test` (Playwright para Electron) |
| `dist/` | gerado (fora do git) |

## Variáveis de ambiente

| Variável | Efeito |
|---|---|
| `JWAR_SERVER_URL` | endereço padrão da primeira abertura |
| `JWAR_HOST_PORT` | primeira porta tentada pelo "Hospedar" (padrão 8080) |
| `JWAR_DESKTOP_USER_DATA` | outra pasta de dados do app (perfil separado) |
| `JWAR_DESKTOP_DEVTOOLS=1` | mostra "Ferramentas de desenvolvedor" no app empacotado |
| `JWAR_TEST_APP` | no `npm test`: caminho de um `jWar.exe` empacotado para testar no lugar do código-fonte |
| `JWAR_TEST_SERVER_URL`, `JWAR_TEST_PORT`, `JWAR_TEST_HOST_PORT`, `JWAR_TEST_SKIP_HOST` | ajustes do `npm test` (veja o topo de `test/e2e.mjs`) |

Screenshots do `npm test`: `docs/design/screenshots/desktop/`.
