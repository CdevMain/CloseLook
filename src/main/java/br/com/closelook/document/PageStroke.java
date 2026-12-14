package br.com.closelook.document;

import br.com.closelook.book.BookMark;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * Risco a lápis, caneta ou marca-texto feito por quem lê um papel. Os pontos ficam em quartos de unidade da página, dois
 * números (x, y) por ponto. Não faz parte do texto: editar a página não mexe nos riscos.
 */
public record PageStroke(BookMark.Tool tool, int color, int[] points) {
    public static final int MAX_PER_PAGE = 160, MAX_POINTS = 160, UNIT = 4;

    /** Espessura na página. */
    public float width() {
        return switch (tool) {
            case PENCIL -> 0.9f;
            case PEN -> 1.1f;
            case HIGHLIGHTER -> 8.5f;
        };
    }

    public int size() {
        return points.length / 2;
    }

    public float x(int i) {
        return points[i * 2] / (float) UNIT;
    }

    public float y(int i) {
        return points[i * 2 + 1] / (float) UNIT;
    }

    /** O que o cliente mandou, dentro da página e só com as tintas que existem; nulo se não é um risco. */
    public PageStroke clean(int w, int h) {
        int n = Math.min(MAX_POINTS, size());
        if (n < 2) return null;
        int[] out = new int[n * 2];
        for (int i = 0; i < n; i++) {
            out[i * 2] = Math.max(0, Math.min(w * UNIT, points[i * 2]));
            out[i * 2 + 1] = Math.max(0, Math.min(h * UNIT, points[i * 2 + 1]));
        }
        return new PageStroke(tool, BookMark.color(tool, color), out);
    }

    /** Distância do ponto ao risco, na página. */
    public double distance(double px, double py) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < size(); i++) {
            double x0 = x(i - 1), y0 = y(i - 1), dx = x(i) - x0, dy = y(i) - y0, len = dx * dx + dy * dy;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((px - x0) * dx + (py - y0) * dy) / len));
            best = Math.min(best, Math.hypot(px - x0 - dx * t, py - y0 - dy * t));
        }
        return Math.max(0, best - width() / 2);
    }

    /** O risco mais recente sob o ponto; -1 se nenhum. */
    public static int at(List<PageStroke> all, double px, double py) {
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).distance(px, py) < 2) return i;
        return -1;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putByte("t", (byte) tool.ordinal());
        t.putInt("c", color);
        t.putIntArray("p", points);
        return t;
    }

    public static PageStroke load(CompoundTag t) {
        return new PageStroke(BookMark.Tool.values()[Math.max(0, Math.min(2, t.getByte("t")))], t.getInt("c"), t.getIntArray("p"));
    }

    public static ListTag saveAll(List<PageStroke> l) {
        ListTag out = new ListTag();
        for (PageStroke s : l) out.add(s.save());
        return out;
    }

    public static List<PageStroke> loadAll(CompoundTag t, String key) {
        List<PageStroke> out = new ArrayList<>();
        ListTag l = t.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size() && i < MAX_PER_PAGE; i++) out.add(load(l.getCompound(i)));
        return out;
    }
}
