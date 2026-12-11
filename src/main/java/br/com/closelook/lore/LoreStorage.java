package br.com.closelook.lore;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Objetos de lore rastreados (world/data/closelook_lore.dat). */
public final class LoreStorage extends SavedData {
    public static final String DATA_NAME = "closelook_lore";
    private final Map<UUID, LoreObject> objects = new LinkedHashMap<>();

    public static LoreStorage get(MinecraftServer server) {
        return server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(LoreStorage::load, LoreStorage::new, DATA_NAME);
    }

    public LoreObject get(UUID id) {
        return id == null ? null : objects.get(id);
    }

    public Collection<LoreObject> all() {
        return Collections.unmodifiableCollection(objects.values());
    }

    public void put(LoreObject o) {
        objects.put(o.id, o);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        objects.values().forEach(o -> l.add(o.save()));
        tag.put("objects", l);
        return tag;
    }

    public static LoreStorage load(CompoundTag tag) {
        LoreStorage s = new LoreStorage();
        ListTag l = tag.getList("objects", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            LoreObject o = LoreObject.load(l.getCompound(i));
            s.objects.put(o.id, o);
        }
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
