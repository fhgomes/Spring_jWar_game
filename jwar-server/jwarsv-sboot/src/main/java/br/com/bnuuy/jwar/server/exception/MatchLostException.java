package br.com.bnuuy.jwar.server.exception;

/**
 * The match exists in the database but is no longer in the server's memory: matches live
 * in memory only, so a restart loses the ones that were being played.
 */
public class MatchLostException extends RuntimeException {

    public MatchLostException(String message) {
        super(message);
    }
}
