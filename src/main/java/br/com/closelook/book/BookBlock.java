package br.com.closelook.book;

import net.minecraft.nbt.CompoundTag;

/** Pedaço do fluxo de uma página de livro: parágrafo (com trechos em negrito/itálico), imagem ou fio. */
public final class BookBlock {
    public enum Kind {TEXT, IMAGE, RULE}

    public static final int BOLD = 1, ITALIC = 2, UNDERLINE = 4;
    public static final int LEFT = 0, CENTER = 1, RIGHT = 2, JUSTIFY = 3;

    public final Kind kind;
    // TEXT
    public String text = "";
    /** Trechos com estilo: trios (início, fim, bits). */
    public int[] spans = new int[0];
    public int align = LEFT;
    /** Recuo da primeira linha e recuo do bloco todo, em "em". */
    public float indent, left;
    public float size = 1f;
    /** Título de capítulo (entra no sumário). */
    public boolean heading;
    /** O parágrafo continua na página seguinte: a última linha também fica justificada. */
    public boolean open;
    /** Texto encostado à direita na última linha (número da página no sumário). */
    public String tail = "";
    // IMAGE
    public String image = "", alt = "";
    /** Largura em fração da coluna e altura/largura da imagem. */
    public float width = 1f, aspect = 1f;
    /** Letra capitular ou figura à esquerda: o texto contorna. */
    public boolean floating;

    public BookBlock(Kind kind) {
        this.kind = kind;
    }

    public static BookBlock text(String s) {
        BookBlock b = new BookBlock(Kind.TEXT);
        b.text = s;
        return b;
    }

    public int styleAt(int i) {
        for (int k = 0; k + 2 < spans.length; k += 3) if (i >= spans[k] && i < spans[k + 1]) return spans[k + 2];
        return 0;
    }

    /** Parte do texto, com os trechos de estilo recortados. */
    public BookBlock slice(int from, int to) {
        BookBlock b = new BookBlock(kind);
        b.text = text.substring(from, to);
        b.align = align;
        b.left = left;
        b.indent = from == 0 ? indent : 0;
        b.size = size;
        b.heading = heading && from == 0;
        b.open = to < text.length() || open;
        b.tail = to == text.length() ? tail : "";
        java.util.List<Integer> out = new java.util.ArrayList<>();
        for (int k = 0; k + 2 < spans.length; k += 3) {
            int s = Math.max(spans[k], from), e = Math.min(spans[k + 1], to);
            if (s < e) {
                out.add(s - from);
                out.add(e - from);
                out.add(spans[k + 2]);
            }
        }
        b.spans = out.stream().mapToInt(Integer::intValue).toArray();
        return b;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putByte("k", (byte) kind.ordinal());
        switch (kind) {
            case TEXT -> {
                t.putString("t", text);
                if (spans.length > 0) t.putIntArray("s", spans);
                if (align != 0) t.putByte("al", (byte) align);
                if (indent != 0) t.putFloat("in", indent);
                if (left != 0) t.putFloat("le", left);
                if (size != 1) t.putFloat("sz", size);
                if (heading) t.putBoolean("h", true);
                if (open) t.putBoolean("o", true);
                if (!tail.isEmpty()) t.putString("ta", tail);
            }
            case IMAGE -> {
                t.putString("i", image);
                if (!alt.isEmpty()) t.putString("alt", alt);
                t.putFloat("w", width);
                t.putFloat("a", aspect);
                if (floating) t.putBoolean("f", true);
            }
            case RULE -> t.putFloat("w", width);
        }
        return t;
    }

    public static BookBlock load(CompoundTag t) {
        int k = t.getByte("k");
        BookBlock b = new BookBlock(Kind.values()[Math.max(0, Math.min(2, k))]);
        b.text = t.getString("t");
        b.spans = t.getIntArray("s");
        b.align = t.getByte("al");
        b.indent = t.getFloat("in");
        b.left = t.getFloat("le");
        b.size = t.contains("sz") ? t.getFloat("sz") : 1f;
        b.heading = t.getBoolean("h");
        b.open = t.getBoolean("o");
        b.tail = t.getString("ta");
        b.image = t.getString("i");
        b.alt = t.getString("alt");
        b.width = t.contains("w") ? t.getFloat("w") : 1f;
        b.aspect = t.contains("a") ? t.getFloat("a") : 1f;
        b.floating = t.getBoolean("f");
        return b;
    }
}
