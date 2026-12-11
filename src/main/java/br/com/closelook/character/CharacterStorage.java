package br.com.closelook.character;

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

/** Fichas de personagens do mundo (world/data/closelook_characters.dat). */
public final class CharacterStorage extends SavedData {
    public static final String DATA_NAME = "closelook_characters";
    private final Map<UUID, CharacterSheet> sheets = new LinkedHashMap<>();

    public CharacterStorage() {
    }

    public static CharacterStorage get(MinecraftServer server) {
        return server.getLevel(Level.OVERWORLD).getDataStorage()
                .computeIfAbsent(CharacterStorage::load, CharacterStorage::new, DATA_NAME);
    }

    public CharacterSheet get(UUID id) {
        return id == null ? null : sheets.get(id);
    }

    public Collection<CharacterSheet> all() {
        return sheets.values();
    }

    public void put(CharacterSheet c) {
        sheets.put(c.id, c);
        setDirty();
    }

    public boolean remove(UUID id) {
        boolean r = sheets.remove(id) != null;
        if (r) setDirty();
        return r;
    }

    public int countOwnedBy(UUID player) {
        int n = 0;
        for (CharacterSheet c : sheets.values()) if (player.equals(c.owner)) n++;
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        sheets.values().forEach(c -> l.add(c.save()));
        tag.put("sheets", l);
        tag.putInt("format", 1);
        return tag;
    }

    public static CharacterStorage load(CompoundTag tag) {
        CharacterStorage s = new CharacterStorage();
        ListTag l = tag.getList("sheets", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CharacterSheet c = CharacterSheet.load(l.getCompound(i));
            s.sheets.put(c.id, c);
        }
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
