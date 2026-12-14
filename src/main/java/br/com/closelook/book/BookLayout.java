package br.com.closelook.book;

import java.util.ArrayList;
import java.util.List;

/**
 * Diagramação de uma página: quebra as linhas, justifica, contorna capitulares e posiciona as imagens. Serve ao
 * servidor (para saber onde uma página longa precisa continuar em outra folha, com larguras aproximadas) e ao cliente
 * (com a fonte de verdade). As medidas são as da folha: 192 x 256.
 */
public final class BookLayout {
    public static final int PAGE_W = 192, PAGE_H = 256;
    public static final int MARGIN_X = 11, MARGIN_TOP = 10, MARGIN_BOTTOM = 15;
    public static final float TEXT_W = PAGE_W - MARGIN_X * 2, TEXT_H = PAGE_H - MARGIN_TOP - MARGIN_BOTTOM;
    public static final float MAX_SCALE = 0.62f, SPLIT_SCALE = 0.41f, MIN_SCALE = 0.28f;
    public static final float LINE = 9.2f, EM = 8f;

    /** Largura de um caractere na fonte, sem escala. */
    public interface Metrics {
        float width(int codePoint, boolean bold);
    }

    /** Larguras da fonte padrão do jogo (o servidor não tem fonte). */
    public static final Metrics APPROX = (c, bold) -> {
        float w;
        if (c == ' ' || c == 't' || c == 'I' || c == '[' || c == ']' || c == '(' || c == ')') w = c == '(' || c == ')' ? 5 : 4;
        else if (c == 'i' || c == '.' || c == ',' || c == ':' || c == ';' || c == '!' || c == '|' || c == '\'') w = 2;
        else if (c == 'l') w = 3;
        else if (c == 'f' || c == 'k' || c == '"' || c == '{' || c == '}') w = 5;
        else if (c == '@' || c == '~') w = 7;
        else if (c < 0x250) w = 6;
        else w = 8;
        return bold ? w + 1 : w;
    };

    /** Trecho de um bloco em uma linha. {@code gap} é o que cada espaço ganha na justificação. */
    public static final class Line {
        public int block, start, end;
        public float x, y, scale, gap;
        public boolean tail;

        public float height() {
            return LINE * scale;
        }
    }

    public record Picture(int block, float x, float y, float w, float h) {
    }

    public record Rule(float x, float y, float w) {
    }

    public final List<Line> lines = new ArrayList<>();
    public final List<Picture> pictures = new ArrayList<>();
    public final List<Rule> rules = new ArrayList<>();
    public final float scale;
    /** Onde a folha acabou (bloco e caractere); -1 se coube tudo. */
    public int overflowBlock = -1, overflowChar;
    public float height;

    private final BookPage page;
    private final Metrics metrics;

    private BookLayout(BookPage page, Metrics metrics, float scale) {
        this.page = page;
        this.metrics = metrics;
        this.scale = scale;
    }

    public boolean fits() {
        return overflowBlock < 0;
    }

    /** A maior letra em que a página inteira cabe (ou a menor permitida). */
    public static BookLayout fit(BookPage page, Metrics m, float min) {
        BookLayout best = null;
        for (float s = MAX_SCALE; s >= min - 0.001f; s -= 0.02f) {
            best = at(page, m, s);
            if (best.fits()) return best;
        }
        return best;
    }

    public static BookLayout at(BookPage page, Metrics m, float scale) {
        BookLayout l = new BookLayout(page, m, scale);
        l.run();
        return l;
    }

    private float width(BookBlock b, int i) {
        return metrics.width(b.text.codePointAt(i), (b.styleAt(i) & BookBlock.BOLD) != 0);
    }

    /** Posição horizontal (na folha) do caractere {@code i} da linha. */
    public float xAt(Line l, int i) {
        BookBlock b = page.blocks.get(l.block);
        String s = l.tail ? b.tail : b.text;
        float x = 0;
        for (int k = l.start; k < Math.min(i, l.end); ) {
            int cp = s.codePointAt(k);
            x += metrics.width(cp, !l.tail && (b.styleAt(k) & BookBlock.BOLD) != 0) + (cp == ' ' ? l.gap : 0);
            k += Character.charCount(cp);
        }
        return l.x + x * l.scale;
    }

    /** Caractere da linha mais perto de {@code x}. */
    public int charAt(Line l, float x) {
        String s = page.blocks.get(l.block).text;
        int i = l.start;
        while (i < l.end) {
            int n = i + Character.charCount(s.codePointAt(i));
            if (x < (xAt(l, i) + xAt(l, n)) / 2) return i;
            i = n;
        }
        return l.end;
    }

    /** Linha de texto sob o ponto da folha, ou nulo. */
    public Line lineAt(float x, float y) {
        for (Line l : lines)
            if (!l.tail && y >= l.y - 0.5f && y < l.y + l.height() && x >= l.x - 3 && x <= xAt(l, l.end) + 3) return l;
        return null;
    }

    private void run() {
        float y = 0, floatRight = 0, floatBottom = -1, img = Math.min(1f, scale / (MAX_SCALE - 0.1f));
        for (int bi = 0; bi < page.blocks.size(); bi++) {
            BookBlock b = page.blocks.get(bi);
            boolean first = lines.isEmpty() && pictures.isEmpty() && rules.isEmpty();
            switch (b.kind) {
                case RULE -> {
                    y = Math.max(y, floatBottom) + 3;
                    if (y + 3 > TEXT_H) {
                        stop(bi, 0);
                        return;
                    }
                    float w = TEXT_W * b.width;
                    rules.add(new Rule((TEXT_W - w) / 2, y, w));
                    y += 4;
                }
                case IMAGE -> {
                    float w = TEXT_W * Math.min(1f, b.width) * (b.width >= 0.95f ? 1f : img), h = w * b.aspect;
                    float room = TEXT_H - (first ? 0 : 2);
                    // A legenda fica na mesma folha da figura.
                    BookBlock next = bi + 1 < page.blocks.size() ? page.blocks.get(bi + 1) : null;
                    if (!b.floating && next != null && next.kind == BookBlock.Kind.TEXT && next.align == BookBlock.CENTER && !next.heading
                            && next.text.length() < 160) room -= LINE * scale * (1 + next.text.length() / 45) + 5;
                    if (h > room) {
                        w *= room / h;
                        h = room;
                    }
                    // Espremer um pouco a imagem é melhor do que jogá-la sozinha para outra folha.
                    float from = b.floating ? y : Math.max(y, floatBottom) + (first ? 0 : 2);
                    if (from + h > TEXT_H && !b.floating && TEXT_H - from > h * 0.6f) {
                        float k = (TEXT_H - from) / h;
                        w *= k;
                        h *= k;
                    }
                    if (from + h > TEXT_H + 0.01f) {
                        stop(bi, 0);
                        return;
                    }
                    if (b.floating) {
                        pictures.add(new Picture(bi, 0, from, w, h));
                        floatRight = w + 2.5f;
                        floatBottom = from + h;
                    } else {
                        pictures.add(new Picture(bi, (TEXT_W - w) / 2, from, w, h));
                        y = from + h + 3;
                    }
                }
                case TEXT -> {
                    float s = scale * b.size, em = EM * s;
                    if (b.heading && y < floatBottom) y = floatBottom;
                    if (!first) y += b.heading ? 4 * scale : 2.2f * scale;
                    float blockLeft = Math.min(TEXT_W * 0.45f, b.left * em);
                    int i = 0, n = b.text.length();
                    boolean firstLine = true;
                    while (i < n) {
                        if (y + LINE * s > TEXT_H + 0.01f) {
                            stop(bi, i);
                            return;
                        }
                        float x0 = blockLeft + (firstLine ? b.indent * em : 0);
                        if (y < floatBottom) x0 = Math.max(floatRight, 0) + blockLeft;
                        x0 = Math.max(0, Math.min(TEXT_W * 0.7f, x0));
                        float avail = (TEXT_W - x0 - (b.align == BookBlock.CENTER ? blockLeft : 0)) / s;
                        int end = breakLine(b, i, avail);
                        int vis = end;
                        while (vis > i && (b.text.charAt(vis - 1) == ' ' || b.text.charAt(vis - 1) == '\n')) vis--;
                        Line l = new Line();
                        l.block = bi;
                        l.start = i;
                        l.end = vis;
                        l.scale = s;
                        l.y = y;
                        float w = 0;
                        int spaces = 0;
                        for (int k = i; k < vis; k += Character.charCount(b.text.codePointAt(k))) {
                            w += width(b, k);
                            if (b.text.charAt(k) == ' ') spaces++;
                        }
                        float spare = avail - w;
                        boolean hard = end > 0 && b.text.charAt(end - 1) == '\n';
                        if (b.align == BookBlock.JUSTIFY && spaces > 0 && !hard && (end < n || b.open) && spare < avail * 0.35f)
                            l.gap = Math.max(0, spare / spaces);
                        l.x = x0 + (b.align == BookBlock.CENTER ? Math.max(0, spare) * s / 2 : b.align == BookBlock.RIGHT ? Math.max(0, spare) * s : 0);
                        lines.add(l);
                        i = end;
                        firstLine = false;
                        if (i >= n && !b.tail.isEmpty()) {
                            float tw = 0;
                            for (int k = 0; k < b.tail.length(); k += Character.charCount(b.tail.codePointAt(k)))
                                tw += metrics.width(b.tail.codePointAt(k), false);
                            if (l.x + (w + tw + 4) * s > TEXT_W) y += LINE * s;
                            Line t = new Line();
                            t.block = bi;
                            t.end = b.tail.length();
                            t.scale = s;
                            t.tail = true;
                            t.y = y;
                            t.x = Math.max(0, TEXT_W - tw * s);
                            lines.add(t);
                        }
                        y += LINE * s;
                    }
                    if (b.heading) y += 2 * scale;
                }
            }
            height = Math.max(y, floatBottom);
        }
        height = Math.max(y, floatBottom);
    }

    /** Fim (exclusivo) da linha que começa em {@code from}: quebra em espaço, hífen/travessão ou {@code \n}. */
    private int breakLine(BookBlock b, int from, float avail) {
        float w = 0;
        int lastBreak = -1, n = b.text.length();
        for (int i = from; i < n; ) {
            int cp = b.text.codePointAt(i), next = i + Character.charCount(cp);
            if (cp == '\n') return next;
            if (cp == ' ') lastBreak = next;
            w += width(b, i);
            if (w > avail && cp != ' ') return lastBreak > from ? lastBreak : Math.max(i, from + Character.charCount(b.text.codePointAt(from)));
            if (cp == '-' || cp == 0x2014) lastBreak = next;
            i = next;
        }
        return n;
    }

    private void stop(int block, int ch) {
        overflowBlock = block;
        overflowChar = ch;
    }

    /** Divide uma página que não cabe numa folha em quantas forem precisas, sem perder nada. */
    public static List<BookPage> split(BookPage page) {
        List<BookPage> out = new ArrayList<>();
        BookPage rest = page;
        int part = page.part;
        while (true) {
            BookLayout l = fit(rest, APPROX, SPLIT_SCALE);
            int cb = l.overflowBlock, cc = l.overflowChar;
            if (l.fits() || cb == 0 && cc == 0 || part > 100) {
                rest.part = part;
                out.add(rest);
                return out;
            }
            // Título ou capitular não ficam sozinhos no pé da folha.
            if (cc == 0) while (cb > 1 && (rest.blocks.get(cb - 1).heading || rest.blocks.get(cb - 1).floating)) cb--;
            BookPage a = new BookPage(), b = new BookPage();
            a.label = b.label = page.label;
            a.part = part++;
            a.blocks.addAll(rest.blocks.subList(0, cb));
            BookBlock mid = rest.blocks.get(cb);
            int tailFrom = cb;
            if (cc > 0) {
                a.blocks.add(mid.slice(0, cc));
                b.blocks.add(mid.slice(cc, mid.text.length()));
                tailFrom = cb + 1;
            }
            b.blocks.addAll(rest.blocks.subList(tailFrom, rest.blocks.size()));
            out.add(a);
            rest = b;
        }
    }
}
