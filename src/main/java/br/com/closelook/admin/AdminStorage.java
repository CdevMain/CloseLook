package br.com.closelook.admin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dados exclusivos da administração: auditoria e Visão da Verdade (world/data/closelook_admin.dat).
 * Nada daqui é enviado a quem não é administrador.
 */
public final class AdminStorage extends SavedData {
    public static final String DATA_NAME = "closelook_admin";
    public static final int MAX_AUDIT = 2000;

    public record AuditEntry(long time, @Nullable UUID actor, String actorName, String action, String target, String detail) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putLong("t", time);
            if (actor != null) t.putUUID("a", actor);
            t.putString("an", actorName);
            t.putString("act", action);
            t.putString("tg", target);
            t.putString("d", detail);
            return t;
        }

        static AuditEntry load(CompoundTag t) {
            return new AuditEntry(t.getLong("t"), t.hasUUID("a") ? t.getUUID("a") : null, t.getString("an"), t.getString("act"),
                    t.getString("tg"), t.getString("d"));
        }
    }

    public enum TruthCategory {
        EVENT, IDENTITY, RELATION, MOTIVATION, HIDDEN, CONNECTION;

        public String translationKey() {
            return "closelook.truth.category." + name().toLowerCase();
        }

        public static TruthCategory byName(String s) {
            for (TruthCategory c : values()) if (c.name().equals(s)) return c;
            return EVENT;
        }
    }

    /** Informação oficial da DM (acontecimentos, identidades verdadeiras, relações, motivações, conexões ocultas). */
    public static final class TruthEntry {
        public final UUID id;
        public TruthCategory category;
        public String title;
        public String text = "";
        @Nullable
        public UUID investigation;
        public final long createdAt;
        public final String createdByName;
        public long modifiedAt;
        public String modifiedByName;

        public TruthEntry(UUID id, TruthCategory category, String title, long createdAt, String createdByName) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.createdAt = createdAt;
            this.createdByName = createdByName;
            this.modifiedAt = createdAt;
            this.modifiedByName = createdByName;
        }

        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", id);
            t.putString("cat", category.name());
            t.putString("title", title);
            t.putString("text", text);
            if (investigation != null) t.putUUID("inv", investigation);
            t.putLong("created", createdAt);
            t.putString("by", createdByName);
            t.putLong("modified", modifiedAt);
            t.putString("modBy", modifiedByName);
            return t;
        }

        public static TruthEntry load(CompoundTag t) {
            TruthEntry e = new TruthEntry(t.getUUID("id"), TruthCategory.byName(t.getString("cat")), t.getString("title"),
                    t.getLong("created"), t.getString("by"));
            e.text = t.getString("text");
            if (t.hasUUID("inv")) e.investigation = t.getUUID("inv");
            e.modifiedAt = t.getLong("modified");
            e.modifiedByName = t.getString("modBy");
            return e;
        }
    }

    private final List<AuditEntry> audit = new ArrayList<>();
    private final Map<UUID, TruthEntry> truths = new LinkedHashMap<>();

    public static AdminStorage get(MinecraftServer server) {
        return server.getLevel(Level.OVERWORLD).getDataStorage().computeIfAbsent(AdminStorage::load, AdminStorage::new, DATA_NAME);
    }

    public void log(long time, @Nullable UUID actor, String actorName, String action, String target, String detail) {
        audit.add(new AuditEntry(time, actor, actorName == null ? "" : actorName, action, target == null ? "" : target,
                detail == null ? "" : detail));
        while (audit.size() > MAX_AUDIT) audit.remove(0);
        setDirty();
    }

    public List<AuditEntry> audit() {
        return Collections.unmodifiableList(audit);
    }

    public TruthEntry truth(UUID id) {
        return id == null ? null : truths.get(id);
    }

    public Collection<TruthEntry> truths() {
        return Collections.unmodifiableCollection(truths.values());
    }

    public void putTruth(TruthEntry e) {
        truths.put(e.id, e);
        setDirty();
    }

    public TruthEntry removeTruth(UUID id) {
        TruthEntry e = truths.remove(id);
        if (e != null) setDirty();
        return e;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag a = new ListTag();
        audit.forEach(x -> a.add(x.save()));
        tag.put("audit", a);
        ListTag t = new ListTag();
        truths.values().forEach(x -> t.add(x.save()));
        tag.put("truths", t);
        return tag;
    }

    public static AdminStorage load(CompoundTag tag) {
        AdminStorage s = new AdminStorage();
        ListTag a = tag.getList("audit", Tag.TAG_COMPOUND);
        for (int i = 0; i < a.size(); i++) s.audit.add(AuditEntry.load(a.getCompound(i)));
        ListTag t = tag.getList("truths", Tag.TAG_COMPOUND);
        for (int i = 0; i < t.size(); i++) {
            TruthEntry e = TruthEntry.load(t.getCompound(i));
            s.truths.put(e.id, e);
        }
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
