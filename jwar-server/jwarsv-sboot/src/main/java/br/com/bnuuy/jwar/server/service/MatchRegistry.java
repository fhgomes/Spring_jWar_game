package br.com.bnuuy.jwar.server.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

/**
 * Holds the matches living in memory, keyed by match id. A finished match stays here so
 * its final map can still be seen; everything is lost when the server restarts.
 */
@Component
public class MatchRegistry {

    private final ConcurrentMap<UUID, MatchSession> sessions = new ConcurrentHashMap<>();

    public void register(MatchSession session) {
        sessions.put(session.getMatchId(), session);
    }

    public MatchSession get(UUID matchId) {
        return sessions.get(matchId);
    }
}
