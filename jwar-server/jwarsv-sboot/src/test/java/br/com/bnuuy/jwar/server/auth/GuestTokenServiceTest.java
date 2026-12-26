package br.com.bnuuy.jwar.server.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.bnuuy.jwar.server.exception.UnauthorizedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("GuestTokenService -- signed session token of guest mode")
class GuestTokenServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-test";
    private final GuestTokenService service = new GuestTokenService(SECRET);

    @Test
    @DisplayName("a token issued here verifies back to the same uid")
    void roundTrip() {
        assertEquals("guest-abc123", service.verify(service.issue("guest-abc123")));
    }

    @Test
    @DisplayName("a changed signature is rejected")
    void tamperedSignature() {
        String token = service.issue("guest-abc123");
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");
        UnauthorizedException ex = assertThrows(UnauthorizedException.class, () -> service.verify(tampered));
        assertEquals("INVALID_TOKEN", ex.getCode());
    }

    @Test
    @DisplayName("the signature of one uid does not open another uid")
    void swappedUid() {
        String[] mine = service.issue("guest-mine").split("\\.");
        String[] other = service.issue("guest-other").split("\\.");
        String forged = mine[0] + "." + other[1] + "." + mine[2];
        assertThrows(UnauthorizedException.class, () -> service.verify(forged));
    }

    @Test
    @DisplayName("a token signed with another secret is rejected")
    void otherSecret() {
        String foreign = new GuestTokenService("another-secret-with-32-characters-ok").issue("guest-abc123");
        assertNotEquals(foreign, service.issue("guest-abc123"));
        assertThrows(UnauthorizedException.class, () -> service.verify(foreign));
    }

    @Test
    @DisplayName("garbage, blank and stub-style tokens are rejected")
    void garbage() {
        assertThrows(UnauthorizedException.class, () -> service.verify(null));
        assertThrows(UnauthorizedException.class, () -> service.verify("  "));
        assertThrows(UnauthorizedException.class, () -> service.verify("dev:someone"));
        assertThrows(UnauthorizedException.class, () -> service.verify("g1.@@@.@@@"));
        assertThrows(UnauthorizedException.class, () -> service.verify("g1.only-two"));
    }

    @Test
    @DisplayName("a missing or short secret stops the server from starting")
    void shortSecret() {
        assertThrows(IllegalStateException.class, () -> new GuestTokenService(null));
        assertThrows(IllegalStateException.class, () -> new GuestTokenService("short"));
    }
}
