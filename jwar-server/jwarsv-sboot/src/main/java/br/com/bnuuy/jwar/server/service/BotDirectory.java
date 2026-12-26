package br.com.bnuuy.jwar.server.service;

import br.com.bnuuy.jwar.server.domain.User;
import br.com.bnuuy.jwar.server.exception.ConflictException;
import br.com.bnuuy.jwar.server.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The cast of bots. A bot is an ordinary row of {@code users} with provider {@code bot}
 * and a synthetic identity, created the first time it is needed and shared by every room:
 * "Bot Napoleão" is the same user wherever it plays.
 */
@Component
@RequiredArgsConstructor
public class BotDirectory {

    public static final String PROVIDER = "bot";

    private record Persona(String slug, String displayName) {}

    /** More names than a room can hold bots (5), so there is always a free one. */
    private static final List<Persona> CAST = List.of(
        new Persona("napoleao", "Bot Napoleão"),
        new Persona("cleopatra", "Bot Cleópatra"),
        new Persona("alexandre", "Bot Alexandre"),
        new Persona("joana", "Bot Joana d'Arc"),
        new Persona("cesar", "Bot Júlio César"),
        new Persona("gengis", "Bot Gengis Khan"),
        new Persona("anibal", "Bot Aníbal"),
        new Persona("boadiceia", "Bot Boadiceia")
    );

    private final UserRepository userRepository;

    public static boolean isBot(User user) {
        return user != null && PROVIDER.equals(user.getProvider());
    }

    /** The first bot of the cast that is not among {@code memberIds}. */
    @Transactional
    public User pickFor(Set<UUID> memberIds) {
        for (Persona persona : CAST) {
            User bot = userRepository.findByFirebaseUid(PROVIDER + ":" + persona.slug())
                .orElseGet(() -> create(persona));
            if (!memberIds.contains(bot.getId())) {
                return bot;
            }
        }
        throw new ConflictException("Não há mais bots disponíveis", "NO_BOTS_AVAILABLE");
    }

    private User create(Persona persona) {
        Instant now = Instant.now();
        User bot = new User();
        bot.setId(UUID.randomUUID());
        bot.setFirebaseUid(PROVIDER + ":" + persona.slug());
        bot.setEmail("bot-" + persona.slug() + "@bot.jwar.local");
        bot.setEmailVerified(false);
        bot.setDisplayName(persona.displayName());
        bot.setProvider(PROVIDER);
        bot.setCreatedAt(now);
        bot.setUpdatedAt(now);
        return userRepository.save(bot);
    }
}
