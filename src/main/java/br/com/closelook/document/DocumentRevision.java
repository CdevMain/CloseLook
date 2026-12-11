package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.List;
import java.util.UUID;

/**
 * Estado completo de um documento depois de uma alteração: quem fez, quando, o quê e o conteúdo
 * resultante. A revisão 1 (criação ou cópia) é sempre preservada como conteúdo original.
 */
public record DocumentRevision(int number, UUID author, String authorName, long time, String action, String title,
                               List<DocumentPage> pages) {

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("n", number);
        if (author != null) t.putUUID("by", author);
        t.putString("name", authorName);
        t.putLong("at", time);
        t.putString("action", action);
        t.putString("title", title);
        t.put("pages", DocumentPage.saveAll(pages));
        return t;
    }

    public static DocumentRevision load(CompoundTag t) {
        return new DocumentRevision(t.getInt("n"), t.hasUUID("by") ? t.getUUID("by") : null, t.getString("name"),
                t.getLong("at"), t.getString("action"), t.getString("title"),
                DocumentPage.loadAll(t.getList("pages", Tag.TAG_COMPOUND)));
    }
}
