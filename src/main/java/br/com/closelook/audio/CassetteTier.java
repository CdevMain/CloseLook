package br.com.closelook.audio;

/** Tipos de fita: mesma aparência, só muda a duração e a cor do rolo. */
public enum CassetteTier {
    NORMAL("cassette", 5 * 60_000, 0xF2F2EE),
    EXTENDED("cassette_extended", 10 * 60_000, 0xE3A33B),
    LARGE("cassette_large", 20 * 60_000, 0xB8322B);

    public final String itemName;
    public final int capacityMs;
    public final int reelColor;

    CassetteTier(String itemName, int capacityMs, int reelColor) {
        this.itemName = itemName;
        this.capacityMs = capacityMs;
        this.reelColor = reelColor;
    }

    public static CassetteTier byCapacity(int ms) {
        for (CassetteTier t : values()) if (t.capacityMs == ms) return t;
        return NORMAL;
    }

    /** mm:ss */
    public static String clock(int ms) {
        int s = Math.max(0, ms) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
