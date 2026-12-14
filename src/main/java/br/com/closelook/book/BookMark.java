package br.com.closelook.book;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Risco feito por um leitor: sublinhado a lápis ou caneta, ou tinta de marca-texto, sobre um trecho da página. */
public record BookMark(Tool tool, int block, int start, int end, int color) {
    public enum Tool {PENCIL, PEN, HIGHLIGHTER}

    public static final int MAX_PER_PAGE = 120;
    public static final int[] PEN_COLORS = {0x1F3A8A, 0x1B1B1F, 0xA61E1E};
    public static final int[] HIGHLIGHT_COLORS = {0xFFE84A, 0x8DF06A, 0xFF8FC4, 0x7AD0FF};
    public static final int PENCIL_COLOR = 0x55534F;

    /** Cor aceita para a ferramenta (o cliente só escolhe entre as tintas que existem). */
    public static int color(Tool t, int wanted) {
        if (t == Tool.PENCIL) return PENCIL_COLOR;
        int[] all = t == Tool.PEN ? PEN_COLORS : HIGHLIGHT_COLORS;
        for (int c : all) if (c == wanted) return c;
        return all[0];
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putByte("t", (byte) tool.ordinal());
        t.putShort("b", (short) block);
        t.putInt("s", start);
        t.putInt("e", end);
        t.putInt("c", color);
        return t;
    }

    public static BookMark load(CompoundTag t) {
        return new BookMark(Tool.values()[Math.max(0, Math.min(2, t.getByte("t")))], t.getShort("b"), t.getInt("s"), t.getInt("e"), t.getInt("c"));
    }

    public static ListTag saveAll(List<BookMark> l) {
        ListTag out = new ListTag();
        for (BookMark m : l) out.add(m.save());
        return out;
    }

    public static List<BookMark> loadAll(CompoundTag t, String key) {
        List<BookMark> out = new ArrayList<>();
        ListTag l = t.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) out.add(load(l.getCompound(i)));
        return out;
    }
}
