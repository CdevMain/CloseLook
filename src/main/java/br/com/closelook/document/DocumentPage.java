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
        ListTag list = new ListTag();
        for (DocumentLayer l : layers) list.add(l.save());
        t.put("layers", list);
        return t;
    }

    public static DocumentPage load(CompoundTag t) {
        DocumentPage p = new DocumentPage();
        p.notes = t.getByte("notes");
        p.crumpled = t.getBoolean("crumpled");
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
