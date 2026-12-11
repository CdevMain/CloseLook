package br.com.closelook.archive;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Item guardado numa pasta, por referência ao registro original (documento ou ficha): nada é
 * duplicado. {@code title}/{@code detail} são cache para exibição (tipo do documento ou da ficha).
 */
public record FolderEntry(UUID id, Kind kind, UUID ref, String title, String detail, UUID addedBy, long addedAt) {
    public enum Kind {DOCUMENT, CHARACTER}

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("kind", kind.name());
        t.putUUID("ref", ref);
        t.putString("title", title);
        t.putString("detail", detail);
        if (addedBy != null) t.putUUID("by", addedBy);
        t.putLong("at", addedAt);
        return t;
    }

    public static FolderEntry load(CompoundTag t) {
        Kind k;
        try {
            k = Kind.valueOf(t.getString("kind"));
        } catch (IllegalArgumentException e) {
            k = Kind.DOCUMENT;
        }
        return new FolderEntry(t.getUUID("id"), k, t.getUUID("ref"), t.getString("title"), t.getString("detail"),
                t.hasUUID("by") ? t.getUUID("by") : null, t.getLong("at"));
    }

    public FolderEntry withCache(String newTitle, String newDetail) {
        return new FolderEntry(id, kind, ref, newTitle, newDetail, addedBy, addedAt);
    }
}
