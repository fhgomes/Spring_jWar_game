package br.com.bnuuy.jwar.server.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** The browser keeps the hashed files; the API and a file that does not exist are never kept. */
@SpringBootTest(properties = {
    "app.auth.mode=guest",
    // Not a credential: any 32+ characters make the test tokens signable.
    "app.auth.guest-secret=only-for-tests-0123456789-abcdefghij"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaticAssetsCacheTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void hashedAssetIsKeptForAYear() throws Exception {
        mockMvc.perform(get("/assets/cache-probe-abc123.js"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }

    @Test
    void missingAssetIsNotKept() throws Exception {
        mockMvc.perform(get("/assets/gone-abc123.js"))
            .andExpect(status().isNotFound())
            .andExpect(header().string("Cache-Control", not(containsString("immutable"))));
    }

    @Test
    void iconIsPublicAndKeptForADay() throws Exception {
        mockMvc.perform(get("/icons/cache-probe.txt"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "max-age=86400, public"));
    }

    /** The browser asks for the manifest without a login: a 403 here means no app to install. */
    @Test
    void manifestIsPublic() throws Exception {
        int answer = mockMvc.perform(get("/manifest.json")).andReturn().getResponse().getStatus();
        assertThat(answer).as("404 in a build without the screen, never 401 or 403").isIn(200, 404);
    }

    @Test
    void apiAnswerIsNotKept() throws Exception {
        mockMvc.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", containsString("no-store")));
    }
}
