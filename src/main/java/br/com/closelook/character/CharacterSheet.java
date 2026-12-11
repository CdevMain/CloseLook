package br.com.closelook.character;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Ficha de personagem. Funciona como elemento do quadro (por referência) e como item físico que
 * pode ser guardado nas pastas do Arquivo. {@code revision} detecta edições concorrentes.
 */
public final class CharacterSheet {
    public final UUID id;
    public UUID owner;
    public String ownerName;
    public final long createdAt;
    public long modifiedAt;
    public int revision;
    public CharacterKind kind = CharacterKind.UNKNOWN;
    public CharacterStatus status = CharacterStatus.UNKNOWN;
    public String photo = "";
    public String name;
    public String age = "", gender = "", description = "", occupation = "", customId = "", nicknames = "",
            lastLocation = "", notes = "";
    public final List<CharacterLink> relations = new ArrayList<>();
    public final List<CharacterLink> documents = new ArrayList<>();

    public CharacterSheet(UUID id, String name, UUID owner, String ownerName, long createdAt) {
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

    /** Campos editáveis no mesmo formato aceito por {@link CharacterRules#apply}. */
    public CompoundTag fields() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.putString("kind", kind.name());
        t.putString("status", status.name());
        t.putString("photo", photo);
        t.putString("age", age);
        t.putString("gender", gender);
        t.putString("description", description);
        t.putString("occupation", occupation);
        t.putString("customId", customId);
        t.putString("nicknames", nicknames);
        t.putString("lastLocation", lastLocation);
        t.putString("notes", notes);
        return t;
    }

    public CompoundTag save() {
        CompoundTag t = fields();
        t.putUUID("id", id);
        if (owner != null) t.putUUID("owner", owner);
        t.putString("ownerName", ownerName == null ? "" : ownerName);
        t.putLong("created", createdAt);
        t.putLong("modified", modifiedAt);
        t.putInt("rev", revision);
        t.put("relations", saveLinks(relations));
        t.put("documents", saveLinks(documents));
        return t;
    }

    public static CharacterSheet load(CompoundTag t) {
        CharacterSheet c = new CharacterSheet(t.getUUID("id"), t.getString("name"), t.hasUUID("owner") ? t.getUUID("owner") : null,
                t.getString("ownerName"), t.getLong("created"));
        c.modifiedAt = t.getLong("modified");
        c.revision = t.getInt("rev");
        c.kind = CharacterKind.byName(t.getString("kind"));
        c.status = CharacterStatus.byName(t.getString("status"));
        c.photo = t.getString("photo");
        c.age = t.getString("age");
        c.gender = t.getString("gender");
        c.description = t.getString("description");
        c.occupation = t.getString("occupation");
        c.customId = t.getString("customId");
        c.nicknames = t.getString("nicknames");
        c.lastLocation = t.getString("lastLocation");
        c.notes = t.getString("notes");
        loadLinks(t.getList("relations", Tag.TAG_COMPOUND), c.relations);
        loadLinks(t.getList("documents", Tag.TAG_COMPOUND), c.documents);
        return c;
    }

    public static ListTag saveLinks(List<CharacterLink> links) {
        ListTag l = new ListTag();
        links.forEach(x -> l.add(x.save()));
        return l;
    }

    public static void loadLinks(ListTag l, List<CharacterLink> into) {
        for (int i = 0; i < l.size(); i++) into.add(CharacterLink.load(l.getCompound(i)));
    }
}
