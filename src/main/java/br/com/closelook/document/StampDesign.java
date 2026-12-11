package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.UUID;

/**
 * Desenho de um carimbo (grade de {@value #SIZE}×{@value #SIZE}) com identidade própria: ao gerar o carimbo,
 * uma semente aleatória escolhe alguns pixels de tinta que saem com a tonalidade levemente diferente. Dois
 * carimbos com o mesmo desenho, mas gerados separadamente, têm "falhas" em lugares diferentes, e uma cópia
 * aparece quando as impressões são comparadas lado a lado.
 */
public record StampDesign(UUID id, byte[] pixels, int color, long seed) {
    public static final int SIZE = 24;
    /** Unidades de página por pixel do carimbo (o carimbo ocupa 48×48 na página). */
    public static final int UNIT = 2;
    public static final int MIN_INK = 6;
    public static final String TAG = "closelook_stamp";
    public static final int[] INKS = {0xB0322A, 0x1F3A7A, 0x2A2622, 0x2F6B3A, 0x5B2A78};

    /** Formatos: o carimbo comum (quadrado) e o de assinatura (fino e largo). O formato sai do tamanho da grade. */
    public enum Shape {
        STAMP(24, 24), SIGNATURE(56, 12);

        public final int w, h;

        Shape(int w, int h) {
            this.w = w;
            this.h = h;
        }

        public int length() {
            return w * h;
        }

        @Nullable
        public static Shape of(int length) {
            for (Shape s : values()) if (s.length() == length) return s;
            return null;
        }
    }

    public static final int MAX_PIXELS = Shape.SIGNATURE.length();

    @Nullable
    public Shape shape() {
        return Shape.of(pixels.length);
    }

    public int width() {
        return widthOf(pixels);
    }

    public int height() {
        return heightOf(pixels);
    }

    public static int widthOf(@Nullable byte[] p) {
        Shape s = p == null ? null : Shape.of(p.length);
        return s == null ? SIZE : s.w;
    }

    public static int heightOf(@Nullable byte[] p) {
        Shape s = p == null ? null : Shape.of(p.length);
        return s == null ? SIZE : s.h;
    }

    public static boolean validPixels(@Nullable byte[] p) {
        if (p == null || Shape.of(p.length) == null) return false;
        int ink = 0;
        for (byte b : p) {
            if (b != 0 && b != 1) return false;
            ink += b;
        }
        return ink >= MIN_INK;
    }

    public static boolean validColor(int color) {
        for (int c : INKS) if (c == (color & 0xFFFFFF)) return true;
        return false;
    }

    public boolean ink(int x, int y) {
        int w = width(), h = height();
        return x >= 0 && y >= 0 && x < w && y < h && y * w + x < pixels.length && pixels[y * w + x] != 0;
    }

    /**
     * Cor do pixel de tinta {@code i}, com a variação de identidade do carimbo (cerca de 1 em 9 pixels). A olho nu
     * a diferença é sutil; com a lupa ({@code magnified}) ela fica bem visível.
     */
    public static int shade(int color, long seed, int i) {
        return shade(color, seed, i, false);
    }

    public static int shade(int color, long seed, int i, boolean magnified) {
        long h = seed ^ (i * 0x9E3779B97F4A7C15L);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        if (Math.floorMod(h, 9) != 0) return color & 0xFFFFFF;
        int delta = (int) (5 + Math.floorMod(h >>> 8, 5)) * ((h & 0x10000) != 0 ? 1 : -1);
        if (magnified) delta *= 4;
        int r = clamp(((color >> 16) & 0xFF) + delta), g = clamp(((color >> 8) & 0xFF) + delta), b = clamp((color & 0xFF) + delta);
        return (r << 16) | (g << 8) | b;
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    public boolean sameDesign(StampDesign o) {
        return o != null && id.equals(o.id) && seed == o.seed && color == o.color && Arrays.equals(pixels, o.pixels);
    }

    // ------------------------------------------------------------------ item

    @Nullable
    public static StampDesign of(ItemStack stack) {
        CompoundTag t = stack.getTagElement(TAG);
        if (t == null || !t.hasUUID("id")) return null;
        byte[] p = t.getByteArray("px");
        if (!validPixels(p)) return null;
        return new StampDesign(t.getUUID("id"), p, t.getInt("color") & 0xFFFFFF, t.getLong("seed"));
    }

    public void write(ItemStack stack) {
        CompoundTag t = stack.getOrCreateTagElement(TAG);
        t.putUUID("id", id);
        t.putByteArray("px", pixels.clone());
        t.putInt("color", color);
        t.putLong("seed", seed);
    }

    /** Número curto mostrado ao jogador (os 6 primeiros dígitos do UUID). */
    public String serial() {
        return id.toString().substring(0, 6).toUpperCase();
    }
}
