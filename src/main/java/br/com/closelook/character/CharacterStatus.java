package br.com.closelook.character;

/** Situação conhecida do personagem. */
public enum CharacterStatus {
    ALIVE(0x5E8C4A), DECEASED(0x2B2B2B), MISSING(0xC08A2E), UNKNOWN(0x7A7A7A);

    private final int color;

    CharacterStatus(int color) {
        this.color = color;
    }

    public int color() {
        return color;
    }

    public String translationKey() {
        return "closelook.character.status." + name().toLowerCase();
    }

    public static CharacterStatus byName(String n) {
        try {
            return valueOf(n);
        } catch (IllegalArgumentException | NullPointerException e) {
            return UNKNOWN;
        }
    }
}
