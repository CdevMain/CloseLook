package br.com.closelook.document;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** Metadados de uma imagem guardada pelo {@link ImageStore}. O conteúdo fica em arquivo, identificado pelo hash. */
public record ImageInfo(String hash, UUID uploader, int width, int height, int bytes, long createdAt) {
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("hash", hash);
        if (uploader != null) t.putUUID("by", uploader);
        t.putInt("w", width);
        t.putInt("h", height);
        t.putInt("bytes", bytes);
        t.putLong("at", createdAt);
        return t;
    }

    public static ImageInfo load(CompoundTag t) {
        return new ImageInfo(t.getString("hash"), t.hasUUID("by") ? t.getUUID("by") : null, t.getInt("w"), t.getInt("h"),
                t.getInt("bytes"), t.getLong("at"));
    }
}
