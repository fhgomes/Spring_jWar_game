# 013 — Partida jogável em DEV: contrato entre servidor e tela

Objetivo: uma pessoa abre o jogo no navegador do celular, digita só o nome, cria uma sala, completa
com bots e joga uma partida inteira de War. Este arquivo é o contrato congelado entre o servidor
(`jwar-server/`) e a tela (`frontend/`). Onde este contrato e o código atual divergem, vale o contrato.

Tudo é JSON. Erros seguem o envelope atual: `{ "code": "...", "message": "texto em PT-BR", ... }`.

## 1. Modo de autenticação "guest"

Propriedade `app.auth.mode` (env `APP_AUTH_MODE`): `firebase` (padrão, comportamento atual) ou `guest`.
Em `guest` o Firebase não é usado em nenhum ponto.

- `POST /api/auth/guest` (público) — corpo `{ "displayName": "Fernando" }` (2 a 20 caracteres depois do trim).
  Resposta `201`: `{ "token": "<opaco>", "user": UserResponse }`. Cada chamada cria um usuário novo
  (`provider = "guest"`). Em modo `firebase` responde `404`.
- O token é opaco para a tela, assinado no servidor com HMAC-SHA256 usando `app.auth.guest-secret`
  (env `APP_AUTH_GUEST_SECRET`, obrigatório e com 32+ caracteres em modo guest; sem ele o servidor não sobe).
  Não expira. Token inválido → `401` com `code` `INVALID_TOKEN`.
- Todas as outras rotas usam `Authorization: Bearer <token>` como hoje. O STOMP CONNECT usa o mesmo cabeçalho.
- `GET /api/me` → `UserResponse` (`id`, `displayName`, `provider`, `createdAt`; `email`/`firebaseUid` podem vir
  preenchidos com valores sintéticos e a tela não os mostra).

A tela decide o modo em tempo de build: `VITE_AUTH_MODE=guest|firebase` (padrão `firebase`). Em `guest` nenhum
código do Firebase é carregado nem inicializado; a tela de entrada é um campo de nome e um botão "Entrar";
o token fica em `localStorage` (`jwar.guest.token`); "Sair" apaga o token.

## 2. Caminho base

A tela é servida atrás de um prefixo (ex.: `/jwar/`) que o gateway remove antes de chegar ao servidor.
O servidor continua na raiz e não sabe do prefixo. A tela usa `VITE_BASE_PATH` (padrão `/`, sempre com barra
no fim): `base` do Vite, `basename` do router, API em `${BASE}api`, WebSocket em `${BASE}ws`.

## 3. Cores

As seis cores são as do motor: `RED`, `BLUE`, `GREEN`, `YELLOW`, `PURPLE`, `GRAY`. A cor escolhida na sala é a
cor do jogador na partida (o motor deixa de sortear cor para quem já tem uma).

## 4. Salas

Rotas existentes mantidas: `POST /api/rooms`, `GET /api/rooms?status=open`, `GET /api/rooms/{id}`,
`POST /api/rooms/{id}/join`, `POST /api/rooms/{id}/leave`, `PATCH /api/rooms/{id}/members/me`,
`POST /api/rooms/{id}/messages`, `POST /api/rooms/{id}/start` → `{ "matchId": "uuid" }`.

Mudanças:

- `RoomDetail` ganha `activeMatchId` (uuid ou ausente): a partida em andamento ou a última encerrada da sala.
- `RoomMemberDto` ganha `bot` (boolean) e `botLevel` (`EASY`, `MEDIUM` ou `HARD`; ausente para pessoas).
  Campos: `userId`, `displayName`, `color`, `isHost`, `bot`, `botLevel`, `joinedAt`.
- `GET /api/rooms/{id}/messages` → lista de `RoomMessageDto` (`id`, `senderId`, `senderName`, `text`, `sentAt`),
  as 50 mais recentes em ordem cronológica.
- `POST /api/rooms/{id}/bots` (só o host, sala `OPEN`) → `RoomDetail`. Adiciona um bot com nome próprio
  ("Bot Napoleão", "Bot Cleópatra"...) e a primeira cor livre. Sala cheia → `400 ROOM_FULL`.
  Corpo opcional `{ "level": "EASY" | "MEDIUM" | "HARD" }` (maiúsculas ou minúsculas); sem corpo o bot é
  `MEDIUM`. Outro valor → `400 INVALID_BOT_LEVEL`. O nível é do assento na sala, não do personagem.
- `DELETE /api/rooms/{id}/bots/{userId}` (só o host) → `RoomDetail`.
- `maxPlayers` aceita 3 a 6. Partida exige 3 a 6 membros (humanos + bots).
- `GET /api/me/matches` → `MatchSummary[]`, agora com `roomName`; a tela usa para "continuar partida".
- Evento `MATCH_STARTED` em `/topic/rooms/{id}`: payload com `matchId`.

### 4.1 Níveis de bot

Todo bot joga só com o que uma pessoa na mesa vê: o tabuleiro, quantas cartas cada um tem e a própria
carta de objetivo. Nenhum nível olha a mão ou o objetivo dos outros.

| Nível | Como joga |
|---|---|
| `EASY` | Conta exércitos em vez de chances (ataca se tem mais que o defensor), espalha os exércitos novos por três frentes ao acaso, ataca pouco por turno e quase não liga para o objetivo. |
| `MEDIUM` | Conhece as chances dos dados e joga pelo objetivo, mas pesa pouco os exércitos que perde, divide os novos em duas frentes e não reforça as fronteiras dos continentes que tem. |
| `HARD` | Joga pelo objetivo, põe os exércitos onde rendem mais, reforça a fronteira dos continentes que tem, poupa exércitos para o que a carta pede e ataca quem está a até 3 conquistas de fechar alguma carta (deduzido do tabuleiro e da lista de cartas, que é pública). |

O objetivo não manda desde a primeira rodada, senão a carta vira segredo aberto: o peso dele é zero nos
primeiros ataques, cresce com as rodadas e só fica total quando o objetivo está ao alcance. Vale também
para as cartas que pedem exércitos em cada território: o bot só começa a enchê-los na mesma curva (numa mesa
de 3, em que todos começam com 14 territórios, encher desde a primeira rodada fechava a carta na rodada 5). Da rodada 18
em diante todos aceitam chances cada vez piores, para as pilhas serem gastas e a partida acabar.

`MEDIUM` e `HARD` só atacam com pelo menos 55% de chance de conquistar (43% com o objetivo ao alcance), o que
exclui 2 contra 1 (42%). Depois da primeira conquista do turno, que garante a carta, só continuam por algo que
valha mais que um território comum: continente, objetivo, eliminar alguém ou segurar quem está para vencer.
Calibrado em 2026-12-29: `MEDIUM` caiu de 7,0 para 4,7 rolagens por turno (rodadas 2 a 12, quatro na mesa) e de
34% para 0% de ataques com menos de 50% de chance; `HARD`, de 6,1 para 4,8 rolagens. Com um bot de cada nível, em
960 partidas, `EASY` venceu 15%, `MEDIUM` 33% e `HARD` 51%.

Medido na calibragem anterior, de 2026-12-26: Em mesa de quatro, dois `HARD` venceram dois `MEDIUM`
em 70% de 800 partidas. Bots `HARD` com carta de destruir um exército miraram o alvo em 34% dos ataques até
a rodada 3 (o mesmo que em qualquer outro adversário) e em 45% daí até a rodada 12. `BotLeagueTest` repete
as duas medições em amostra menor a cada build, exige a ordem `HARD` > `MEDIUM` > `EASY` e grava os números
em `jwar-server/jwarsv-core/build/bot-league.txt` e `bot-focus.txt`.

Ritmo: mesa de 3 bots `HARD` termina na rodada 11 a 12 em mediana (90% até a 23 a 33). Com 5 na mesa a mediana
é 17 a 26.

`PlayerSnapshot` ganha `botLevel` (ausente para pessoas).

## 5. Partida

- `GET /api/matches/{id}` → `GameStateSnapshot` do ponto de vista de quem chama. Com `?movesAfter=<seq>` traz em
  `moves` as jogadas feitas depois dessa, para a tela mostrar uma por uma (o servidor guarda as últimas 200).
- `POST /api/matches/{id}/add-troops` `{ "countryCode": 12, "qty": 1 }` → snapshot.
- `POST /api/matches/{id}/attack` `{ "srcCountryCode": 12, "tgtCountryCode": 13 }` → `{ "result": AttackResultDto, "state": snapshot }`.
  O servidor sempre usa o máximo de dados permitido (não há escolha de dados). `attackerTroops` deixa de existir.
  Conquista: 1 exército entra no território na hora. Se o ataque teve mais de um dado, o snapshot traz
  `pendingConquest` e nada mais anda no turno (`GAME_RULE`) até a escolha em `/occupy`.
- `POST /api/matches/{id}/occupy` `{ "extra": 0 }` → snapshot. Quantos exércitos **a mais** vão para o território
  recém-conquistado, de 0 a `pendingConquest.maxExtra` (manual §7: no máximo os que participaram do último ataque).
- `POST /api/matches/{id}/move-troops` `{ "srcCountryCode", "tgtCountryCode", "qty" }` → snapshot.
- `POST /api/matches/{id}/end-phase` → snapshot. Em `ADD` com tropas por colocar → `400 TROOPS_REMAINING`.
  Em `ADD` com 5 cartas na mão → `400 MUST_EXCHANGE`.
- `POST /api/matches/{id}/exchange-cards` `{ "cardCodes": [1, 7, 30] }` → `{ "troopsAwarded": 4, "state": snapshot }`.
- Regra violada → `400` com `code` `GAME_RULE` e a mensagem do motor em PT-BR. Fora do turno → `400 NOT_YOUR_TURN`.
- Partida que não está mais na memória do servidor (reinício) → `410 MATCH_LOST`.

### GameStateSnapshot

```jsonc
{
  "matchId": "uuid",
  "roomId": "uuid",
  "status": "IN_PROGRESS",            // IN_PROGRESS | FINISHED
  "currentTurnUserId": "uuid",
  "currentPhase": "ADD",              // ADD | ATTACK | MOVE
  "round": 3,                         // rodada, começa em 1
  "firstVictoryRound": 4,             // antes desta rodada o objetivo não encerra a partida
  "players": [
    { "userId": "uuid", "displayName": "Fernando", "color": "RED", "seq": 1,
      "bot": false, "troopsAvailable": 5, "cardCount": 2, "territoryCount": 14, "eliminated": false }
  ],
  "countries": [
    { "code": 12, "key": "BRASIL", "name": "Brasil", "continentCode": 1,
      "ownerUserId": "uuid", "troops": 3, "neighbors": [10, 11, 13] }
  ],
  "continents": [
    { "code": 1, "key": "AMS", "name": "América do Sul", "reward": 2, "ownerUserId": null,
      "troopsPending": 0 }   // bônus do continente que o dono ainda tem a colocar; só cabem nele
  ],
  "log": [ { "seq": 41, "at": "2026-12-26T02:00:00Z", "text": "Bot Napoleão atacou Brasil a partir de Argentina (6, 4 × 5) e conquistou o território." } ],
  "lastMoveSeq": 87,
  "moves": [ { "seq": 87, "type": "ATTACK",   // PLACE | ATTACK | OCCUPY | MOVE | EXCHANGE
      "userId": "uuid", "round": 3, "srcCountryCode": 2, "tgtCountryCode": 1, "attack": { /* AttackResultDto */ },
      "logSeq": 41, "changes": [ { "code": 1, "ownerUserId": "uuid", "troops": 1 } ] } ],  // PLACE/OCCUPY/MOVE/EXCHANGE trazem "qty"
  "winnerUserId": null, "winnerDisplayName": null, "winnerObjective": null,   // preenchidos em FINISHED
  "pendingConquest": { "srcCountryCode": 12, "tgtCountryCode": 13, "maxExtra": 2 },   // ausente quando não há escolha pendente

  // Só do ponto de vista de quem chama (ausentes para quem não é jogador):
  "myObjective": "Conquistar 24 territórios",
  "myCards": [ { "code": 12, "countryKey": "BRASIL", "countryName": "Brasil", "shape": "CIRCLE" } ],  // coringa: countryKey null, shape "JOKER"
  "troopsToDeploy": 5,                // tropas que quem chama ainda tem a colocar (geral + bônus de continente)
  "mustExchange": false,              // true com 5 cartas na mão na fase ADD do próprio turno
  "canExchange": true,                // existe ao menos uma troca válida na mão
  "exchangePrize": 4,                 // tropas da próxima troca
  "cardEarned": true,                 // o turno em curso já garantiu a carta que vem no fim dele
  "lastTurnCard": { "round": 3, "outcome": "DRAWN", "card": { /* como em myCards */ } }
                                      // último turno encerrado por quem chama: DRAWN | NO_CONQUEST | HAND_FULL; "card" só em DRAWN
}
```

- `countries[].key` é o nome do enum do motor (`EClassicCountries.name()`); `code` é o código numérico.
  `neighbors` são os códigos com fronteira, para a tela destacar alvos válidos.
- `log` traz as últimas 40 entradas, em ordem cronológica, em PT-BR, prontas para exibir.
- Bônus de continente: o servidor trata sozinho. `add-troops` em país de um continente inteiro do jogador
  gasta primeiro o bônus daquele continente; `troopsToDeploy` soma tudo.
- Partida encerrada continua consultável (mapa final) enquanto o servidor não reiniciar.

### Eventos STOMP em `/topic/matches/{id}`

Envelope atual `{ type, matchId, payload, timestamp }`. A tela trata qualquer evento como "recarregar o
snapshot" e também faz polling a cada 2,5 s, então o WebSocket é otimização, não requisito.

## 6. Bots

Bot é um membro da sala com `bot: true`. Na vez de um bot o servidor joga sozinho, com pausa visível entre
ações (cerca de 600 ms): troca cartas quando é obrigado ou vale a pena, coloca todas as tropas, ataca enquanto
tiver vantagem, move e passa a vez. Um bot nunca trava a partida: qualquer erro dele encerra o turno dele.

## 7. Regras do motor que passam a valer

- Território conquistado entra na lista do novo dono (contagem de territórios e tropas por rodada corretas).
- Jogador sem territórios está eliminado e não joga mais; as cartas dele vão para quem o eliminou.
- Sobrou um jogador só → ele vence.
- Objetivo "destruir o exército X": vence quem eliminar X; se X for a própria cor, não estiver na partida ou
  for eliminado por outro jogador, o objetivo vira "conquistar 24 territórios".
- Na primeira rodada só se colocam exércitos (sem ataque nem movimento), como no manual.
- O baralho tem 44 cartas: 42 territórios e 2 coringas (códigos 101 e 102). O coringa vale por qualquer figura.
- As trocas valem 4, 6, 8, 10, 12, 15, 20, 25… exércitos, somando as trocas de todos os jogadores.
- Cartas trocadas ficam de fora até o monte acabar; aí são embaralhadas e viram o monte novo.
- Quem elimina alguém e passaria de 5 cartas recebe, por sorteio, só as que faltam para 5.
- **Regra da casa:** ninguém vence por objetivo antes da rodada 4. Objetivo cumprido antes disso vale no fim do
  primeiro turno do jogador a partir da rodada 4, se ainda estiver cumprido. Ficar sozinho na mesa vence sempre.
