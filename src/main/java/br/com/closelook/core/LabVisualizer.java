package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.world.Liquids;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Desenho do código genético em pixel art: uma linha-mestra que sai de um nó único; em cima, uma bolinha por cor de
 * cada líquido; embaixo, uma bolinha por letra do DNA, com a letra. Tudo ligado por linhas de 1 pixel e ampliado
 * sem suavização.
 *
 * <p>A aparência vem do modelo {@code data/closelook/lab/visualizer.png} (editável por datapack): bolinha 7x7 em
 * (0,0) (tons de cinza, tingida pela cor), nó 11x11 em (0,8); em (12,0) a cor das linhas, (13,0) o fundo, (14,0) a cor
 * das letras e (15,0) a borda.</p>
 */
public final class LabVisualizer {
    public static final String TEMPLATE = "lab/visualizer.png";
    private static final int DOT = 7, HUB = 11, STEP = 10, SCALE = 4;
    /** Letras 3x5 (A, C, G, T). */
    private static final int[][] GLYPHS = {
            {0b010, 0b101, 0b111, 0b101, 0b101},
            {0b011, 0b100, 0b100, 0b100, 0b011},
            {0b011, 0b100, 0b101, 0b101, 0b011},
            {0b111, 0b010, 0b010, 0b010, 0b010}};

    private LabVisualizer() {
    }

    @Nullable
    public static BufferedImage template(@Nullable MinecraftServer server) {
        if (server == null) return null;
        var res = server.getResourceManager().getResource(CloseLook.id(TEMPLATE));
        if (res.isEmpty()) return null;
        try (InputStream in = res.get().open()) {
            BufferedImage img = ImageIO.read(in);
            return img != null && img.getWidth() >= 16 && img.getHeight() >= 19 ? img : null;
        } catch (IOException e) {
            CloseLook.LOGGER.warn("Close Look: modelo do visualizador inválido", e);
            return null;
        }
    }

    /** Modelo embutido, usado quando o do datapack não existe. */
    static BufferedImage builtinTemplate() {
        BufferedImage t = new BufferedImage(16, 19, BufferedImage.TYPE_INT_ARGB);
        circle(t, 0, 0, DOT);
        circle(t, 0, 8, HUB);
        t.setRGB(12, 0, 0xFF5A4E3C);
        t.setRGB(13, 0, 0xFFF4EEDF);
        t.setRGB(14, 0, 0xFF2A2622);
        t.setRGB(15, 0, 0xFFB8AC94);
        return t;
    }

    private static void circle(BufferedImage t, int ox, int oy, int size) {
        double c = (size - 1) / 2.0, r = size / 2.0;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                double d = Math.hypot(x - c, y - c);
                if (d > r - 0.2) continue;
                boolean edge = d > r - 1.3;
                boolean light = x + y < size - 2 && d < r - 1.8;
                int v = edge ? 0x90 : light ? 0xFF : 0xD8;
                t.setRGB(ox + x, oy + y, 0xFF000000 | v << 16 | v << 8 | v);
            }
    }

    private static int tint(int gray, int rgb) {
        int a = gray >>> 24, v = gray & 0xFF;
        int r = ((rgb >> 16) & 0xFF) * v / 255, g = ((rgb >> 8) & 0xFF) * v / 255, b = (rgb & 0xFF) * v / 255;
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static void stamp(BufferedImage out, BufferedImage t, int sx, int sy, int size, int x, int y, int rgb) {
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++) {
                int p = t.getRGB(sx + i, sy + j);
                if ((p >>> 24) < 128) continue;
                out.setRGB(x + i, y + j, tint(p, rgb) | 0xFF000000);
            }
    }

    private static void hline(BufferedImage o, int x0, int x1, int y, int c) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) o.setRGB(x, y, c);
    }

    private static void vline(BufferedImage o, int x, int y0, int y1, int c) {
        for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) o.setRGB(x, y, c);
    }

    /** Gera o PNG (já ampliado) do código: cores de cada líquido (índices da paleta) e o DNA. */
    public static byte[] png(@Nullable MinecraftServer server, List<int[]> liquids, String dna) throws IOException {
        return png(server, liquids, dna, false);
    }

    /** Quadradinho da comida: a mesma cor e sombra da bolinha, mas quadrado. */
    private static void square(BufferedImage out, int x, int y, int size, int rgb) {
        for (int j = 0; j < size; j++)
            for (int i = 0; i < size; i++) {
                boolean edge = i == 0 || j == 0 || i == size - 1 || j == size - 1;
                boolean light = !edge && i + j < size - 2 && i < size - 2 && j < size - 2;
                int v = edge ? 0x90 : light ? 0xFF : 0xD8;
                out.setRGB(x + i, y + j, tint(0xFF000000 | v << 16 | v << 8 | v, rgb) | 0xFF000000);
            }
    }

    /** {@code foodFirst}: a primeira fileira (a comida) sai em quadrados; temperos e DNA continuam bolinhas. */
    public static byte[] png(@Nullable MinecraftServer server, List<int[]> liquids, String dna, boolean foodFirst) throws IOException {
        BufferedImage t = template(server);
        if (t == null) t = builtinTemplate();
        int line = t.getRGB(12, 0) | 0xFF000000, bg = t.getRGB(13, 0) | 0xFF000000, ink = t.getRGB(14, 0) | 0xFF000000,
                border = t.getRGB(15, 0) | 0xFF000000;
        int top = 0;
        for (int[] c : liquids) top = Math.max(top, c.length);
        int count = Math.max(Math.max(top, dna.length()), 1);
        // Só as partes que existem: sem líquido não há fileiras de cima; sem DNA não há fileira de baixo.
        int rowsUp = liquids.size();
        int left = 4 + HUB + 6;
        int w = left + count * STEP + 4;
        int spine = Math.max(4 + HUB / 2 + 2, 4 + rowsUp * (DOT + 5) + 2);
        int h = dna.isEmpty() ? spine + 8 : spine + 6 + DOT + 8 + 4;
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) o.setRGB(x, y, bg);
        hline(o, 0, w - 1, 0, border);
        hline(o, 0, w - 1, h - 1, border);
        vline(o, 0, 0, h - 1, border);
        vline(o, w - 1, 0, h - 1, border);
        // Linha-mestra saindo do nó único
        int hubX = 4, hubY = spine - HUB / 2;
        hline(o, hubX + HUB, w - 6, spine, line);
        stamp(o, t, 0, 8, HUB, hubX, hubY, 0x6A5E4C);
        // Líquidos: fileiras acima da linha-mestra, cada bolinha ligada para baixo
        for (int r = 0; r < liquids.size(); r++) {
            int[] code = liquids.get(r);
            int y = spine - 4 - (r + 1) * (DOT + 5) + 2;
            for (int i = 0; i < code.length; i++) {
                int x = left + i * STEP;
                if (r == 0) vline(o, x + DOT / 2, y + DOT, spine, line);
                else vline(o, x + DOT / 2, y + DOT, y + DOT + 4, line);
                if (i > 0) hline(o, x - STEP + DOT, x - 1, y + DOT / 2, line);
                int rgb = Liquids.PALETTE[Math.floorMod(code[i], Liquids.PALETTE.length)];
                if (foodFirst && r == 0) square(o, x, y, DOT, rgb);
                else stamp(o, t, 0, 0, DOT, x, y, rgb);
            }
        }
        // DNA: abaixo, cada letra com sua bolinha e o glifo
        for (int i = 0; i < dna.length(); i++) {
            int li = Math.max(0, Liquids.LETTERS.indexOf(dna.charAt(i)));
            int x = left + i * STEP, y = spine + 6;
            vline(o, x + DOT / 2, spine, y - 1, line);
            stamp(o, t, 0, 0, DOT, x, y, Liquids.LETTER_COLORS[li]);
            int[] g = GLYPHS[li];
            for (int gy = 0; gy < 5; gy++)
                for (int gx = 0; gx < 3; gx++)
                    if ((g[gy] >> (2 - gx) & 1) != 0) o.setRGB(x + 2 + gx, y + DOT + 2 + gy, ink);
        }
        // Ampliação inteira (pixel perfeito) que caiba no limite de imagens do mod.
        int k = Math.max(1, Math.min(SCALE, br.com.closelook.document.ImageStore.MAX_DIMENSION / Math.max(w, h)));
        BufferedImage big = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h * k; y++) for (int x = 0; x < w * k; x++) big.setRGB(x, y, o.getRGB(x / k, y / k));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(big, "png", out);
        return out.toByteArray();
    }
}
