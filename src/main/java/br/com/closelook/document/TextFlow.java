package br.com.closelook.document;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Distribuição do texto em linhas contornando retângulos que bloqueiam a escrita (imagens da página).
 * Em cada faixa de linha o texto usa o maior trecho livre; se nenhum trecho livre tiver a largura mínima,
 * a linha é pulada e o texto espera o fim da imagem. Independente de cliente: recebe a função de quebra.
 */
public final class TextFlow {
    /** Trecho livre menor que isto não recebe texto (a linha é pulada). */
    public static final int MIN_SEGMENT = 30;
    private static final int MAX_LINES = 400;

    private TextFlow() {
    }

    /** Retângulo bloqueado em coordenadas locais do texto (sem escala). */
    public record Block(double x0, double y0, double x1, double y1) {
    }

    public record Line(String text, int x, int y, int width) {
    }

    /**
     * @param lineBreak (texto restante, largura) → índice da quebra (como {@code StringSplitter.findLineBreak})
     */
    public static List<Line> layout(String text, int width, int lineHeight, List<Block> blocks,
                                    BiFunction<String, Integer, Integer> lineBreak) {
        List<Line> out = new ArrayList<>();
        String rest = text == null ? "" : text;
        int y = 0;
        int guard = 0;
        while (!rest.isEmpty() && guard++ < MAX_LINES) {
            int[] seg = freeSegment(blocks, y, y + lineHeight, width);
            if (seg[1] < Math.min(MIN_SEGMENT, width)) {
                y += lineHeight;
                continue;
            }
            if (rest.charAt(0) == '\n') {
                out.add(new Line("", seg[0], y, seg[1]));
                rest = rest.substring(1);
                y += lineHeight;
                continue;
            }
            int idx = lineBreak.apply(rest, seg[1]);
            if (idx <= 0) idx = Math.min(rest.length(), Math.max(1, rest.offsetByCodePoints(0, 1)));
            idx = Math.min(idx, rest.length());
            String line = rest.substring(0, idx);
            rest = rest.substring(idx);
            if (!rest.isEmpty() && (rest.charAt(0) == ' ' || rest.charAt(0) == '\n')) rest = rest.substring(1);
            out.add(new Line(line.stripTrailing(), seg[0], y, seg[1]));
            y += lineHeight;
        }
        return out;
    }

    /** Altura ocupada pelas linhas (ao menos uma linha). */
    public static int height(List<Line> lines, int lineHeight) {
        return lines.isEmpty() ? lineHeight : lines.get(lines.size() - 1).y() + lineHeight;
    }

    /** Maior trecho horizontal livre {x, largura} dentro de [0, width) na faixa [top, bottom). */
    static int[] freeSegment(List<Block> blocks, int top, int bottom, int width) {
        List<double[]> taken = new ArrayList<>();
        for (Block b : blocks)
            if (b.y1() > top && b.y0() < bottom && b.x1() > 0 && b.x0() < width)
                taken.add(new double[]{Math.max(0, b.x0()), Math.min(width, b.x1())});
        if (taken.isEmpty()) return new int[]{0, width};
        taken.sort((a, b) -> Double.compare(a[0], b[0]));
        int bestX = 0, bestW = 0;
        double cursor = 0;
        for (double[] t : taken) {
            if (t[0] > cursor) {
                int x = (int) Math.ceil(cursor), w = (int) Math.floor(t[0]) - x;
                if (w > bestW) {
                    bestX = x;
                    bestW = w;
                }
            }
            cursor = Math.max(cursor, t[1]);
        }
        if (cursor < width) {
            int x = (int) Math.ceil(cursor), w = width - x;
            if (w > bestW) {
                bestX = x;
                bestW = w;
            }
        }
        return new int[]{bestX, Math.max(0, bestW)};
    }
}
