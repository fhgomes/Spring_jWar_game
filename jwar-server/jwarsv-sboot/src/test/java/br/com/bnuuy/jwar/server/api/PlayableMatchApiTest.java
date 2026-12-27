package br.com.bnuuy.jwar.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The path of specs/013-dev-playable/contract.md over HTTP, in guest mode: a person gives
 * a name, opens a room, fills it with bots and plays their first turns against them.
 */
@SpringBootTest(properties = {
    "app.auth.mode=guest",
    // Not a credential: any 32+ characters make the test tokens signable.
    "app.auth.guest-secret=only-for-tests-0123456789-abcdefghij"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Playable match over HTTP -- guest, room with bots, first turns")
class PlayableMatchApiTest {

    private static final long TURN_DEADLINE_MS = 30_000;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("a guest session opens /api/me and a tampered token is refused")
    void guestSession() throws Exception {
        JsonNode login = guest("  Fernando  ");
        String token = login.get("token").asText();

        assertThat(login.at("/user/displayName").asText()).isEqualTo("Fernando");
        assertThat(login.at("/user/provider").asText()).isEqualTo("guest");
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(login.at("/user/id").asText()));

        // First character of the signature: all of its bits count, unlike the last one of a base64 text.
        int at = token.lastIndexOf('.') + 1;
        String tampered = token.substring(0, at) + (token.charAt(at) == 'A' ? 'B' : 'A') + token.substring(at + 1);
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + tampered))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
        mockMvc.perform(post("/api/auth/guest").contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"F\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("room with bots, match snapshot, turn rules and an attack, as the contract describes")
    void playFirstTurnsAgainstBots() throws Exception {
        JsonNode login = guest("Ana");
        String token = login.get("token").asText();
        String me = login.at("/user/id").asText();

        // --- room
        JsonNode room = json(mockMvc.perform(authed(post("/api/rooms"), token)
                .content("{\"name\":\"Sala da Ana\",\"maxPlayers\":3}"))
            .andExpect(status().isCreated()).andReturn());
        String roomId = room.get("id").asText();
        assertThat(room.has("activeMatchId")).isFalse();

        // A bot nobody chose a level for plays at the medium one.
        mockMvc.perform(authed(post("/api/rooms/" + roomId + "/bots"), token)).andExpect(status().isOk());
        JsonNode full = json(mockMvc.perform(authed(post("/api/rooms/" + roomId + "/bots"), token)
                .content("{\"level\":\"hard\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.members.length()").value(3))
            .andExpect(jsonPath("$.members[0].bot").value(false))
            .andExpect(jsonPath("$.members[0].isHost").value(true))
            .andExpect(jsonPath("$.members[0].botLevel").doesNotExist())
            .andExpect(jsonPath("$.members[1].bot").value(true))
            .andExpect(jsonPath("$.members[1].displayName").value("Bot Napoleão"))
            .andExpect(jsonPath("$.members[1].botLevel").value("MEDIUM"))
            .andExpect(jsonPath("$.members[2].botLevel").value("HARD"))
            .andReturn());
        String myColor = full.at("/members/0/color").asText();
        mockMvc.perform(authed(post("/api/rooms/" + roomId + "/bots"), token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("ROOM_FULL"));
        String cleopatra = full.at("/members/2/userId").asText();
        mockMvc.perform(authed(delete("/api/rooms/" + roomId + "/bots/" + cleopatra), token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.members.length()").value(2));
        mockMvc.perform(authed(post("/api/rooms/" + roomId + "/bots"), token).content("{\"level\":\"genius\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_BOT_LEVEL"));
        mockMvc.perform(authed(post("/api/rooms/" + roomId + "/bots"), token).content("{\"level\":\"EASY\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.members[2].botLevel").value("EASY"));

        mockMvc.perform(authed(post("/api/rooms/" + roomId + "/messages"), token).content("{\"text\":\"oi\"}"))
            .andExpect(status().isCreated());
        mockMvc.perform(authed(get("/api/rooms/" + roomId + "/messages"), token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].text").value("oi"))
            .andExpect(jsonPath("$[0].senderName").value("Ana"));

        // --- match
        String matchId = json(mockMvc.perform(authed(post("/api/rooms/" + roomId + "/start"), token))
            .andExpect(status().isOk()).andReturn()).get("matchId").asText();
        mockMvc.perform(authed(get("/api/rooms/" + roomId), token))
            .andExpect(jsonPath("$.activeMatchId").value(matchId));
        mockMvc.perform(authed(get("/api/me/matches"), token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].matchId").value(matchId))
            .andExpect(jsonPath("$[0].roomName").value("Sala da Ana"));
        mockMvc.perform(authed(get("/api/matches/" + java.util.UUID.randomUUID()), token))
            .andExpect(status().isNotFound());

        // Round 1: the bots before Ana place their armies by themselves.
        JsonNode state = awaitMyTurn(matchId, token, me, 1);
        assertThat(state.get("roomId").asText()).isEqualTo(roomId);
        assertThat(state.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(state.get("currentPhase").asText()).isEqualTo("ADD");
        assertThat(state.get("players")).hasSize(3);
        assertThat(state.get("countries")).hasSize(42);
        assertThat(state.get("continents")).hasSize(6);
        assertThat(state.at("/countries/0/key").asText()).isNotBlank();
        assertThat(state.at("/countries/0/neighbors").size()).isPositive();
        assertThat(state.at("/continents/0/key").asText()).isEqualTo("AMS");
        assertThat(state.at("/continents/0/reward").asInt()).isEqualTo(2);
        assertThat(state.get("log").size()).isPositive();
        assertThat(state.at("/log/0/text").asText()).isNotBlank();
        assertThat(state.get("myObjective").asText()).isNotBlank();
        assertThat(state.get("myCards")).isEmpty();
        assertThat(state.get("mustExchange").asBoolean()).isFalse();
        assertThat(state.get("exchangePrize").asInt()).isEqualTo(4);
        assertThat(state.get("troopsToDeploy").asInt()).isPositive();
        JsonNode mePlayer = player(state, me);
        assertThat(mePlayer.get("color").asText()).isEqualTo(myColor);
        assertThat(mePlayer.get("bot").asBoolean()).isFalse();
        assertThat(mePlayer.has("botLevel")).isFalse();
        List<String> botLevels = new ArrayList<>();
        state.get("players").forEach(seat -> {
            if (seat.get("bot").asBoolean()) {
                botLevels.add(seat.get("botLevel").asText());
            }
        });
        assertThat(botLevels).containsExactlyInAnyOrder("MEDIUM", "EASY");
        assertThat(mePlayer.get("territoryCount").asInt()).isEqualTo(14);

        mockMvc.perform(authed(post("/api/matches/" + matchId + "/end-phase"), token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("TROOPS_REMAINING"));
        int[] front = frontOf(state, me);
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/attack"), token)
                .content("{\"srcCountryCode\":" + front[0] + ",\"tgtCountryCode\":" + front[1] + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("GAME_RULE"))
            .andExpect(jsonPath("$.message").isNotEmpty());

        placeEverything(matchId, token, me, front[0]);
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/end-phase"), token)).andExpect(status().isOk());

        // Round 2: armies, then an attack with the dice rolled by the server.
        state = awaitMyTurn(matchId, token, me, 2);
        front = frontOf(state, me);
        placeEverything(matchId, token, me, front[0]);
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/end-phase"), token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentPhase").value("ATTACK"))
            .andExpect(jsonPath("$.currentTurnUserId").value(me));
        JsonNode attack = json(mockMvc.perform(authed(post("/api/matches/" + matchId + "/attack"), token)
                .content("{\"srcCountryCode\":" + front[0] + ",\"tgtCountryCode\":" + front[1] + "}"))
            .andExpect(status().isOk()).andReturn());
        assertThat(attack.at("/result/srcCountry").asInt()).isEqualTo(front[0]);
        assertThat(attack.at("/result/targetCountry").asInt()).isEqualTo(front[1]);
        assertThat(attack.at("/result/attackers").size()).isBetween(1, 3);
        assertThat(attack.at("/result/defense").size()).isBetween(1, 3);
        assertThat(attack.at("/state/matchId").asText()).isEqualTo(matchId);
        JsonNode log = attack.at("/state/log");
        assertThat(log.get(log.size() - 1).get("text").asText()).startsWith("Ana atacou ");

        // A conquest with more than one die waits for the choice; without one there is nothing to occupy.
        JsonNode pending = attack.at("/state/pendingConquest");
        if (pending.isObject()) {
            assertThat(pending.get("tgtCountryCode").asInt()).isEqualTo(front[1]);
            mockMvc.perform(authed(post("/api/matches/" + matchId + "/occupy"), token).content("{\"extra\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingConquest").doesNotExist());
        }
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/occupy"), token).content("{\"extra\":0}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("GAME_RULE"));
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/occupy"), token).content("{}"))
            .andExpect(status().isBadRequest());

        // Somebody who is not at the table sees the board, not Ana's hand, and cannot play.
        String visitor = guest("Visitante").get("token").asText();
        mockMvc.perform(authed(get("/api/matches/" + matchId), visitor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.countries.length()").value(42))
            .andExpect(jsonPath("$.myObjective").doesNotExist())
            .andExpect(jsonPath("$.troopsToDeploy").doesNotExist());
        mockMvc.perform(authed(post("/api/matches/" + matchId + "/end-phase"), visitor))
            .andExpect(status().isForbidden());
    }

    /* ----- helpers ----- */

    private JsonNode guest(String displayName) throws Exception {
        return json(mockMvc.perform(post("/api/auth/guest").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("displayName", displayName))))
            .andExpect(status().isCreated()).andReturn());
    }

    private MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    private JsonNode snapshot(String matchId, String token) throws Exception {
        return json(mockMvc.perform(authed(get("/api/matches/" + matchId), token))
            .andExpect(status().isOk()).andReturn());
    }

    private JsonNode awaitMyTurn(String matchId, String token, String me, int round) throws Exception {
        long deadline = System.currentTimeMillis() + TURN_DEADLINE_MS;
        JsonNode state = snapshot(matchId, token);
        while (!(me.equals(state.path("currentTurnUserId").asText()) && state.get("round").asInt() == round)
            && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
            state = snapshot(matchId, token);
        }
        assertThat(state.path("currentTurnUserId").asText()).as("turn of the person in round %s", round).isEqualTo(me);
        assertThat(state.get("round").asInt()).isEqualTo(round);
        return state;
    }

    private JsonNode player(JsonNode state, String userId) {
        for (JsonNode player : state.get("players")) {
            if (userId.equals(player.get("userId").asText())) {
                return player;
            }
        }
        throw new AssertionError("player not in the snapshot: " + userId);
    }

    /** A territory of the player and a neighbour of it held by somebody else: {own, enemy}. */
    private int[] frontOf(JsonNode state, String me) {
        for (JsonNode country : state.get("countries")) {
            if (!me.equals(country.get("ownerUserId").asText())) {
                continue;
            }
            for (JsonNode neighbor : country.get("neighbors")) {
                if (!me.equals(country(state, neighbor.asInt()).get("ownerUserId").asText())) {
                    return new int[] {country.get("code").asInt(), neighbor.asInt()};
                }
            }
        }
        throw new AssertionError("the player has no border with an enemy");
    }

    private JsonNode country(JsonNode state, int code) {
        for (JsonNode country : state.get("countries")) {
            if (country.get("code").asInt() == code) {
                return country;
            }
        }
        throw new AssertionError("country not in the snapshot: " + code);
    }

    /**
     * Places every army: on {@code preferred} what may go there and, when the rest is the
     * bonus of a continent, one by one on the other territories until the server takes it.
     */
    private void placeEverything(String matchId, String token, String me, int preferred) throws Exception {
        JsonNode state = snapshot(matchId, token);
        List<Integer> candidates = new ArrayList<>(List.of(preferred));
        for (JsonNode country : state.get("countries")) {
            if (me.equals(country.get("ownerUserId").asText())) {
                candidates.add(country.get("code").asInt());
            }
        }
        int guard = 0;
        while (state.get("troopsToDeploy").asInt() > 0 && guard++ < 200) {
            int before = state.get("troopsToDeploy").asInt();
            for (int code : candidates) {
                int qty = code == preferred && guard == 1 ? before : 1;
                MvcResult result = mockMvc.perform(authed(post("/api/matches/" + matchId + "/add-troops"), token)
                    .content("{\"countryCode\":" + code + ",\"qty\":" + qty + "}")).andReturn();
                if (result.getResponse().getStatus() == 200) {
                    break;
                }
            }
            state = snapshot(matchId, token);
            assertThat(state.get("troopsToDeploy").asInt()).as("armies left to place").isLessThan(before);
        }
        assertThat(state.get("troopsToDeploy").asInt()).isZero();
    }
}
