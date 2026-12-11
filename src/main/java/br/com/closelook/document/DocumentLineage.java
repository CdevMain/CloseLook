package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Origem de uma cópia: documento de onde foi copiada ({@code parent}), o original da cadeia
 * ({@code root}), a geração (1 = cópia direta do original) e a revisão da fonte no momento da cópia.
 */
public record DocumentLineage(UUID parent, String parentTitle, UUID root, int generation, int sourceRevision,
                              UUID copiedBy, String copiedByName, long copiedAt) {

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("parent", parent);
        t.putString("parentTitle", parentTitle);
        t.putUUID("root", root);
        t.putInt("gen", generation);
        t.putInt("srcRev", sourceRevision);
        if (copiedBy != null) t.putUUID("by", copiedBy);
        t.putString("byName", copiedByName);
        t.putLong("at", copiedAt);
        return t;
    }

    public static DocumentLineage load(CompoundTag t) {
        return new DocumentLineage(t.getUUID("parent"), t.getString("parentTitle"), t.getUUID("root"), t.getInt("gen"),
                t.getInt("srcRev"), t.hasUUID("by") ? t.getUUID("by") : null, t.getString("byName"), t.getLong("at"));
    }
}
