package io.github.drizefrize0.vetocore.houses;

import java.util.Locale;

/** What a renter uses their house for (/house type). It shows on the board by the door and in /house list. */
public enum HouseType {

    HOME("Home", "RED_BED", "Just a nice place to live."),
    SHOP("Shop", "EMERALD", "Put items in a chest, hit it with the item, type a price. Anyone can buy, only you open the chest."),
    CLAN("Clan office", "WHITE_BANNER", "Your clan's name shows on the board. Let members build with /house trust."),
    CAMPAIGN("Campaign HQ", "GOLDEN_HELMET", "While you run for mayor, the board shows \"Vote for you\" and your slogan."),
    GAMES("Games room", "TARGET", "Rule 6.3: write the rules and the odds on a sign, always pay out, in-game money only."),
    GALLERY("Gallery", "PAINTING", "Hang your map art, items and builds. Visitors can look but not take."),
    LOUNGE("Lounge", "CAMPFIRE", "A warm place to sit, talk and go AFK.");

    /** Name on the board. */
    public final String label;
    /** Bukkit material for the menu. */
    final String icon;
    /** Told to the renter when they pick it. */
    final String hint;

    HouseType(String label, String icon, String hint) {
        this.label = label;
        this.icon = icon;
        this.hint = hint;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Null for an unknown word. */
    public static HouseType of(String id) {
        for (HouseType t : values()) {
            if (t.id().equalsIgnoreCase(id)) {
                return t;
            }
        }
        return null;
    }
}
