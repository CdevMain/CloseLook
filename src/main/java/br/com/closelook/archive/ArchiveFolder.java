package br.com.closelook.archive;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pasta de arquivo do Close Look: UUID, nome, dono, data de criação, conteúdo e participantes. */
public final class ArchiveFolder {
    public record Member(UUID id, String name, FolderRole role) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("name", name);
            t.putString("role", role.name());
            return t;
        }

        static Member load(CompoundTag t) {
            return new Member(t.getUUID("id"), t.getString("name"), FolderRole.byName(t.getString("role")));
        }
    }

    public final UUID id;
    public String name;
    public UUID owner;
    public String ownerName;
    public final long createdAt;
    public long modifiedAt;
    public int revision;
    public final List<FolderEntry> entries = new ArrayList<>();
    public final Map<UUID, Member> members = new LinkedHashMap<>();

    public ArchiveFolder(UUID id, String name, UUID owner, String ownerName, long createdAt) {
        this.id = id;
        this.name = name;
        this.owner = owner;
        this.ownerName = ownerName;
        this.createdAt = createdAt;
        this.modifiedAt = createdAt;
    }

    public boolean isOwner(UUID player) {
        return owner != null && owner.equals(player);
    }

    public void touch(long now) {
        revision++;
        modifiedAt = now;
    }

    public FolderEntry entry(UUID entryId) {
        for (FolderEntry e : entries) if (e.id().equals(entryId)) return e;
        return null;
    }

    public boolean holds(UUID ref) {
        for (FolderEntry e : entries) if (e.ref().equals(ref)) return true;
        return false;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        if (owner != null) t.putUUID("owner", owner);
        t.putString("ownerName", ownerName == null ? "" : ownerName);
        t.putLong("created", createdAt);
        t.putLong("modified", modifiedAt);
        t.putInt("rev", revision);
        ListTag e = new ListTag();
        entries.forEach(x -> e.add(x.save()));
        t.put("entries", e);
        ListTag m = new ListTag();
        members.values().forEach(x -> m.add(x.save()));
        t.put("members", m);
        return t;
    }

    public static ArchiveFolder load(CompoundTag t) {
        ArchiveFolder f = new ArchiveFolder(t.getUUID("id"), t.getString("name"), t.hasUUID("owner") ? t.getUUID("owner") : null,
                t.getString("ownerName"), t.getLong("created"));
        f.modifiedAt = t.getLong("modified");
        f.revision = t.getInt("rev");
        ListTag e = t.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < e.size(); i++) f.entries.add(FolderEntry.load(e.getCompound(i)));
        ListTag m = t.getList("members", Tag.TAG_COMPOUND);
        for (int i = 0; i < m.size(); i++) {
            Member x = Member.load(m.getCompound(i));
            f.members.put(x.id(), x);
        }
        return f;
    }
}
