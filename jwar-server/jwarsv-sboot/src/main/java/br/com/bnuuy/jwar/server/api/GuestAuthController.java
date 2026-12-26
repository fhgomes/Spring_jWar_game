package br.com.bnuuy.jwar.server.api;

import br.com.bnuuy.jwar.server.api.mapper.UserMapper;
import br.com.bnuuy.jwar.server.auth.FirebaseAuthService;
import br.com.bnuuy.jwar.server.auth.GuestAuthService;
import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.dto.GuestLoginRequest;
import br.com.bnuuy.jwar.server.dto.GuestLoginResponse;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.exception.NotFoundException;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guest mode entry point: a display name is enough to get a session.
 * In any other auth mode the route answers 404.
 */
@RestController
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Auth", description = "Account creation and authentication helpers")
public class GuestAuthController {

    private static final int MIN_NAME = 2;
    private static final int MAX_NAME = 20;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final FirebaseAuthService authService;
    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Value("${app.auth.mode:firebase}")
    private String authMode;

    @Operation(summary = "Guest mode: create a user from a display name and return its session token")
    @PostMapping("/api/auth/guest")
    public ResponseEntity<GuestLoginResponse> guest(@RequestBody(required = false) GuestLoginRequest request) {
        if (!"guest".equalsIgnoreCase(authMode)) {
            throw new NotFoundException("Recurso não encontrado");
        }
        String name = normalize(request != null ? request.displayName() : null);
        if (name.length() < MIN_NAME || name.length() > MAX_NAME) {
            throw new BadRequestException(
                "O nome deve ter de " + MIN_NAME + " a " + MAX_NAME + " caracteres", "INVALID_DISPLAY_NAME");
        }

        byte[] random = new byte[16];
        RANDOM.nextBytes(random);
        String uid = "guest-" + HexFormat.of().formatHex(random);

        Instant now = Instant.now();
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFirebaseUid(uid);
        user.setEmail(uid + "@guest.local");
        user.setEmailVerified(true);
        user.setDisplayName(name);
        user.setProvider(GuestAuthService.PROVIDER);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        User saved = userRepository.save(user);
        log.info("Guest user created id={}", saved.getId());

        return ResponseEntity.status(HttpStatus.CREATED)
            .body(new GuestLoginResponse(authService.createCustomToken(uid), userMapper.toResponse(saved)));
    }

    /** Trims, drops control characters and collapses inner whitespace. */
    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\p{Cntrl}", " ").trim().replaceAll("\\s+", " ");
    }
}
