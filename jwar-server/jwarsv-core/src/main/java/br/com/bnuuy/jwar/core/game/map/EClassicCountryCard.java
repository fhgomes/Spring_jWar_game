package br.com.bnuuy.jwar.core.game.map;

import static java.lang.String.format;

import br.com.bnuuy.jwar.core.exceptions.GameRulesException;
import lombok.Getter;

/**
 * Represents the country cards in the Classic War game.
 * Each card is associated with a country and has a shape (Triangle, Circle, or Square), except
 * for the two jokers, which have no country and stand for any shape.
 */
@Getter
public enum EClassicCountryCard {
    // América do Sul
    BRA(EClassicCountries.BRA, ECardShape.TRIANGLE),
    ARG(EClassicCountries.ARG, ECardShape.CIRCLE),
    PER(EClassicCountries.PER, ECardShape.SQUARE),
    VEN(EClassicCountries.VEN, ECardShape.TRIANGLE),

    // América do Norte
    MEX(EClassicCountries.MEX, ECardShape.CIRCLE),
    CAL(EClassicCountries.CAL, ECardShape.SQUARE),
    NVA(EClassicCountries.NVA, ECardShape.TRIANGLE),
    VAN(EClassicCountries.VAN, ECardShape.CIRCLE),
    GRO(EClassicCountries.GRO, ECardShape.SQUARE),
    MAC(EClassicCountries.MAC, ECardShape.TRIANGLE),
    LAB(EClassicCountries.LAB, ECardShape.CIRCLE),
    OTW(EClassicCountries.OTW, ECardShape.SQUARE),
    ALA(EClassicCountries.ALA, ECardShape.TRIANGLE),

    // Europa
    ISL(EClassicCountries.ISL, ECardShape.CIRCLE),
    ENG(EClassicCountries.ENG, ECardShape.SQUARE),
    ALE(EClassicCountries.ALE, ECardShape.TRIANGLE),
    FRA(EClassicCountries.FRA, ECardShape.CIRCLE),
    SWD(EClassicCountries.SWD, ECardShape.SQUARE),
    POL(EClassicCountries.POL, ECardShape.TRIANGLE),
    MOS(EClassicCountries.MOS, ECardShape.CIRCLE),

    // África
    ARL(EClassicCountries.ARL, ECardShape.SQUARE),
    EGY(EClassicCountries.EGY, ECardShape.TRIANGLE),
    SUD(EClassicCountries.SUD, ECardShape.CIRCLE),
    CON(EClassicCountries.CON, ECardShape.SQUARE),
    MAD(EClassicCountries.MAD, ECardShape.TRIANGLE),
    ADS(EClassicCountries.ADS, ECardShape.CIRCLE),

    // Oceania
    SUM(EClassicCountries.SUM, ECardShape.SQUARE),
    AUS(EClassicCountries.AUS, ECardShape.TRIANGLE),
    NVG(EClassicCountries.NVG, ECardShape.CIRCLE),
    BOR(EClassicCountries.BOR, ECardShape.SQUARE),

    // Ásia
    SIB(EClassicCountries.SIB, ECardShape.TRIANGLE),
    ORI(EClassicCountries.ORI, ECardShape.CIRCLE),
    ARA(EClassicCountries.ARA, ECardShape.SQUARE),
    VIE(EClassicCountries.VIE, ECardShape.TRIANGLE),
    OMK(EClassicCountries.OMK, ECardShape.CIRCLE),
    CHI(EClassicCountries.CHI, ECardShape.SQUARE),
    MON(EClassicCountries.MON, ECardShape.TRIANGLE),
    JAP(EClassicCountries.JAP, ECardShape.CIRCLE),
    DUD(EClassicCountries.DUD, ECardShape.SQUARE),
    CHT(EClassicCountries.CHT, ECardShape.TRIANGLE),
    VLD(EClassicCountries.VLD, ECardShape.CIRCLE),
    IND(EClassicCountries.IND, ECardShape.SQUARE),

    // Coringas
    JOKER_1(101),
    JOKER_2(102);

    private static final String NO_CARD_FOR_CODE = "Não existe carta de código [%d]";
    private static final String NO_CARD_FOR_COUNTRY = "No card found for country: [%s]";

    /** Identifies the card: the code of its country or, for a joker, a code no country uses. */
    private final int code;
    /** Null for a joker. */
    private final EClassicCountries country;
    private final ECardShape shape;

    EClassicCountryCard(EClassicCountries country, ECardShape shape) {
        this.code = country.getCode();
        this.country = country;
        this.shape = shape;
    }

    EClassicCountryCard(int jokerCode) {
        this.code = jokerCode;
        this.country = null;
        this.shape = ECardShape.JOKER;
    }

    public boolean isJoker() {
        return shape == ECardShape.JOKER;
    }

    /** Name of the country or, for a joker, of the joker itself, in PT-BR. */
    public String getName() {
        return isJoker() ? shape.getDescription() : country.getName();
    }

    /**
     * Gets the card by its code.
     *
     * @param code the code of the card
     * @return the card
     * @throws GameRulesException if there is no card with the given code
     */
    public static EClassicCountryCard getByCode(int code) {
        for (EClassicCountryCard card : values()) {
            if (card.code == code) {
                return card;
            }
        }
        throw new GameRulesException(format(NO_CARD_FOR_CODE, code));
    }

    /**
     * Gets the country card by country enum.
     *
     * @param country the country enum
     * @return the country card
     * @throws GameRulesException if no card is found for the given country
     */
    public static EClassicCountryCard getByCountry(EClassicCountries country) {
        for (EClassicCountryCard card : values()) {
            if (card.getCountry() == country) {
                return card;
            }
        }
        throw new GameRulesException(format(NO_CARD_FOR_COUNTRY, country.getName()));
    }
}
