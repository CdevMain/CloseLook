package br.com.closelook.archive;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pastas de arquivo do mundo (world/data/closelook_folders.dat). A pasta existe independente de
 * onde está (dentro de um Arquivo ou como item): quebrar o bloco não apaga seu conteúdo.
 */
public final class FolderStorage extends SavedData {
    public static final String DATA_NAME = "closelook_folders";
    private final Map<UUID, ArchiveFolder> folders = new LinkedHashMap<>();

    public static FolderStorage get(MinecraftServer server) {
        return server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(FolderStorage::load, FolderStorage::new, DATA_NAME);
    }

    public ArchiveFolder get(UUID id) {
        return id == null ? null : folders.get(id);
    }

    public Collection<ArchiveFolder> all() {
        return folders.values();
    }

    public void put(ArchiveFolder f) {
        folders.put(f.id, f);
        setDirty();
    }

    public int countOwnedBy(UUID player) {
        int n = 0;
        for (ArchiveFolder f : folders.values()) if (player.equals(f.owner)) n++;
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        folders.values().forEach(f -> l.add(f.save()));
        tag.put("folders", l);
        tag.putInt("format", 1);
        return tag;
    }

    public static FolderStorage load(CompoundTag tag) {
        FolderStorage s = new FolderStorage();
        ListTag l = tag.getList("folders", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            ArchiveFolder f = ArchiveFolder.load(l.getCompound(i));
            s.folders.put(f.id, f);
        }
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
