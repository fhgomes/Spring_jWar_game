package br.com.bnuuy.jwar.server.auth;

import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.exception.BadRequestException;
import br.com.bnuuy.jwar.server.exception.UnauthorizedException;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import lombok.RequiredArgsConstructor;

/**
 * Guest mode ({@code app.auth.mode=guest}): identity is a signed token issued by this server
 * for a user that only gave a display name. No Firebase involved.
 */
@RequiredArgsConstructor
public class GuestAuthService implements FirebaseAuthService {

    public static final String PROVIDER = "guest";

    private final GuestTokenService tokenService;
    private final UserRepository userRepository;

    @Override
    public VerifiedToken verifyIdToken(String idToken) {
        String uid = tokenService.verify(idToken);
        // A valid signature for a user that no longer exists (database reset) is not a session.
        User user = userRepository.findByFirebaseUid(uid)
            .orElseThrow(() -> new UnauthorizedException("Token inválido", "INVALID_TOKEN"));
        return new VerifiedToken(uid, user.getEmail(), true, user.getDisplayName(), PROVIDER);
    }

    @Override
    public CreatedUser createUser(String email, String password, String displayName) {
        throw new BadRequestException("Cadastro por e-mail não está disponível neste ambiente", "GUEST_MODE");
    }

    @Override
    public String createCustomToken(String uid) {
        return tokenService.issue(uid);
    }

    @Override
    public void updateUser(String uid, String displayName, String photoUrl) {
        // The profile lives only in the local users table.
    }

    @Override
    public void deleteUser(String uid) {
        // Nothing outside the local users table to delete.
    }
}
