package br.com.closelook.character;

/** Papel do personagem na investigação. */
public enum CharacterKind {
    SUSPECT(0xB4553F), VICTIM(0x7A2E3A), WITNESS(0x4F7A8C), INVESTIGATOR(0x3F6E4A), ORGANIZATION(0x6A5B8C),
    SECONDARY(0x8C7A5B), UNKNOWN(0x5B5B5B);

    private final int color;

    CharacterKind(int color) {
        this.color = color;
    }

    public int color() {
        return color;
    }

    public String translationKey() {
        return "closelook.character.kind." + name().toLowerCase();
    }

    public static CharacterKind byName(String n) {
        try {
            return valueOf(n);
        } catch (IllegalArgumentException | NullPointerException e) {
            return UNKNOWN;
        }
    }
}
