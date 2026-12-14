package br.com.closelook.book;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/** Página de um livro importado, com o número impresso na edição original ({@code label}). */
public final class BookPage {
    /** Número da página no livro real ("12", "xiv"); vazio nas páginas sem número (rosto, dedicatória). */
    public String label = "";
    /** Página original longa demais para uma folha: 0 é a primeira parte, 1 em diante as continuações. */
    public int part;
    public final List<BookBlock> blocks = new ArrayList<>();

    public boolean hasText() {
        for (BookBlock b : blocks) if (b.kind == BookBlock.Kind.TEXT) return true;
        return false;
    }

    public boolean references(String hash) {
        for (BookBlock b : blocks) if (b.kind == BookBlock.Kind.IMAGE && hash.equals(b.image)) return true;
        return false;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("label", label);
        if (part > 0) t.putByte("part", (byte) Math.min(127, part));
        ListTag l = new ListTag();
        for (BookBlock b : blocks) l.add(b.save());
        t.put("blocks", l);
        return t;
    }

    public static BookPage load(CompoundTag t) {
        BookPage p = new BookPage();
        p.label = t.getString("label");
        p.part = t.getByte("part");
        ListTag l = t.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) p.blocks.add(BookBlock.load(l.getCompound(i)));
        return p;
    }
}
