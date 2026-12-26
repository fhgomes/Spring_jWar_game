package br.com.bnuuy.jwar.server.dto;

/** A card in the caller's hand. A joker has no country: {@code countryKey} null and shape {@code JOKER}. */
public record CardSnapshot(int code, String countryKey, String countryName, String shape) {}
