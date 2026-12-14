package br.com.closelook.lab;

import br.com.closelook.world.Liquids;
import net.minecraft.nbt.CompoundTag;

/**
 * Vírus montado no microscópio. As cores vêm da química que está na lâmina e a assinatura (DNA) é de quem forneceu o
 * material — ou de quem montou, se a lâmina não tinha DNA. Colhido num tubo e injetado, infecta (veja {@link Infection}).
 * Nas pontas aparecem só as primeiras letras da assinatura; a centrífuga separa o DNA inteiro.
 */
public record Virus(String name, Shape shape, int body, int spots, int spikes, int count, int length, String donor) {
    public enum Shape {CUBE, SPHERE, STAR, RING, HELIX, CRYSTAL, PHAGE}

    public static final int MIN_SPIKES = 4, MAX_SPIKES = 12, MIN_LENGTH = 1, MAX_LENGTH = 4, MAX_NAME = 24;

    public Virus {
        name = clean(name);
        body = Math.floorMod(body, Liquids.PALETTE.length);
        spots = Math.floorMod(spots, Liquids.PALETTE.length);
        spikes = Math.floorMod(spikes, Liquids.PALETTE.length);
        count = Math.max(MIN_SPIKES, Math.min(MAX_SPIKES, count));
        length = Math.max(MIN_LENGTH, Math.min(MAX_LENGTH, length));
    }

    private static String clean(String s) {
        String t = s == null ? "" : net.minecraft.util.StringUtil.stripColor(s).replaceAll("\\p{Cntrl}", "").trim();
        return t.length() > MAX_NAME ? t.substring(0, MAX_NAME) : t;
    }

    public String dna() {
        return Liquids.dna(donor);
    }

    /** Letras visíveis nas pontas; as outras só com a centrífuga. */
    public String visibleDna() {
        String d = dna();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) b.append(i < count / 2 ? d.charAt(i) : '?');
        return Liquids.dnaPretty(b.toString());
    }

    /** Código de cores do vírus, para reagir como qualquer substância. */
    public int[] code() {
        return new int[]{body, body, body, spots, spots, spikes};
    }

    /** Estabilidade, aderência, densidade e variação, em %. Saem da forma, das pontas e do DNA. */
    public int[] traits() {
        int h = 0;
        for (char c : dna().toCharArray()) h = h * 4 + Math.max(0, Liquids.LETTERS.indexOf(c)) & 0xFFFFFF;
        int distinct = (int) java.util.stream.IntStream.of(body, spots, spikes).distinct().count();
        int stability = 90 - length * 8 - (distinct - 1) * 9 - shape.ordinal() * 3;
        int grip = count * 5 + length * 9;
        int density = new int[]{82, 88, 46, 38, 52, 74, 60}[shape.ordinal()] - length * 2;
        int variation = 10 + Math.floorMod(h, 45) + distinct * 12;
        return new int[]{pct(stability), pct(grip), pct(density), pct(variation)};
    }

    private static int pct(int v) {
        return Math.max(1, Math.min(99, v));
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("shape", shape.name());
        t.putInt("body", body);
        t.putInt("spots", spots);
        t.putInt("spikes", spikes);
        t.putInt("count", count);
        t.putInt("length", length);
        t.putString("donor", donor);
        return t;
    }

    public static Virus load(CompoundTag t) {
        Shape s = Shape.CUBE;
        for (Shape x : Shape.values()) if (x.name().equals(t.getString("shape"))) s = x;
        return new Virus(t.getString("name"), s, t.getInt("body"), t.getInt("spots"), t.getInt("spikes"), t.getInt("count"), t.getInt("length"),
                t.getString("donor"));
    }
}
