package br.com.bnuuy.jwar.server.dto;

/** Optional body of "add a bot": the level it plays at (EASY, MEDIUM or HARD); medium when absent. */
public record AddBotRequest(String level) {}
