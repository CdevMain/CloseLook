package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * Página de um documento. {@code notes} = 0 é uma página comum; 1 a 4 é um grupo de notas
 * pequenas na mesma página (cada camada indica a nota pelo {@code slot}). {@code crumpled}
 * sobrepõe a textura de papel amassado sem alterar as camadas.
 */
public final class DocumentPage {
    public int notes;
    public boolean crumpled;
    public final List<DocumentLayer> layers = new ArrayList<>();
    /** Borda de uma folha que saiu de outro documento: inteira, rasgada à mão ou cortada com tesoura. */
    public static final byte WHOLE = 0, TORN = 1, CUT = 2;
    public byte edge;
    /** Papel da origem, quando a folha solta tem outro tipo ("" = o do próprio documento). */
    public String paper = "";
    /** Folha de livro importado: a página e os riscos dos leitores (só o servidor grava). */
    public br.com.closelook.book.BookPage book;
    public List<br.com.closelook.book.BookMark> bookMarks = List.of();

    /** Riscos a lápis, caneta e marca-texto de quem leu; só mudam pela operação própria. */
    public List<PageStroke> strokes = List.of();

    /** Copia o que não se edita (borda, papel, página de livro e riscos) da versão que já estava gravada. */
    public void keepOrigin(DocumentPage old) {
        edge = old.edge;
        paper = old.paper;
        book = old.book;
        bookMarks = old.bookMarks;
        strokes = old.strokes;
    }

    public static DocumentPage blank() {
        return new DocumentPage();
    }

    public static DocumentPage noteGroup() {
        DocumentPage p = new DocumentPage();
        p.notes = 1;
        return p;
    }

    public boolean isNoteGroup() {
        return notes > 0;
    }

    public DocumentPage copy() {
        return load(save());
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        if (notes > 0) t.putByte("notes", (byte) notes);
        if (crumpled) t.putBoolean("crumpled", true);
        if (edge != WHOLE) t.putByte("edge", edge);
        if (!paper.isEmpty()) t.putString("paper", paper);
        if (book != null) {
            t.put("book", book.save());
            t.put("bookMarks", br.com.closelook.book.BookMark.saveAll(bookMarks));
        }
        if (!strokes.isEmpty()) t.put("strokes", PageStroke.saveAll(strokes));
        ListTag list = new ListTag();
        for (DocumentLayer l : layers) list.add(l.save());
        t.put("layers", list);
        return t;
    }

    public static DocumentPage load(CompoundTag t) {
        DocumentPage p = new DocumentPage();
        p.notes = t.getByte("notes");
        p.crumpled = t.getBoolean("crumpled");
        p.edge = t.getByte("edge");
        p.paper = t.getString("paper");
        if (t.contains("book", Tag.TAG_COMPOUND)) {
            p.book = br.com.closelook.book.BookPage.load(t.getCompound("book"));
            p.bookMarks = br.com.closelook.book.BookMark.loadAll(t, "bookMarks");
        }
        if (t.contains("strokes")) p.strokes = PageStroke.loadAll(t, "strokes");
        ListTag list = t.getList("layers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) p.layers.add(DocumentLayer.load(list.getCompound(i)));
        return p;
    }

    public static ListTag saveAll(List<DocumentPage> pages) {
        ListTag list = new ListTag();
        for (DocumentPage p : pages) list.add(p.save());
        return list;
    }

    public static List<DocumentPage> loadAll(ListTag list) {
        List<DocumentPage> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) out.add(load(list.getCompound(i)));
        return out;
    }

    public static List<DocumentPage> copyAll(List<DocumentPage> pages) {
        List<DocumentPage> out = new ArrayList<>();
        for (DocumentPage p : pages) out.add(p.copy());
        return out;
    }
}
