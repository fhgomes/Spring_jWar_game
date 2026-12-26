package br.com.bnuuy.jwar.server.auth;

import br.com.bnuuy.jwar.server.exception.UnauthorizedException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs and verifies the opaque session token of guest mode.
 *
 * <p>Format: {@code g1.<base64url(uid)>.<base64url(HMAC-SHA256(uid))>}. The token does not expire;
 * it stops working when the secret changes or the user row disappears.</p>
 */
public class GuestTokenService {

    static final String PREFIX = "g1";
    static final int MIN_SECRET_LENGTH = 32;
    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public GuestTokenService(String secret) {
        if (secret == null || secret.trim().length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                "app.auth.guest-secret (env APP_AUTH_GUEST_SECRET) must have at least "
                    + MIN_SECRET_LENGTH + " characters when app.auth.mode=guest");
        }
        this.key = new SecretKeySpec(secret.trim().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    public String issue(String uid) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return PREFIX + "." + encoder.encodeToString(uid.getBytes(StandardCharsets.UTF_8))
            + "." + encoder.encodeToString(sign(uid));
    }

    /** Returns the uid carried by a token this service issued; anything else is rejected. */
    public String verify(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedException("Token de autenticação ausente", "UNAUTHENTICATED");
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3 || !PREFIX.equals(parts[0])) {
            throw invalid();
        }
        String uid;
        byte[] signature;
        try {
            uid = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            signature = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
        if (uid.isBlank() || !MessageDigest.isEqual(sign(uid), signature)) {
            throw invalid();
        }
        return uid;
    }

    private byte[] sign(String uid) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(uid.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 unavailable", ex);
        }
    }

    private static UnauthorizedException invalid() {
        return new UnauthorizedException("Token inválido", "INVALID_TOKEN");
    }
}
