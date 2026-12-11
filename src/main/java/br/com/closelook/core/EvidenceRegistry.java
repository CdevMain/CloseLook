package br.com.closelook.core;

import br.com.closelook.audio.CassetteTier;
import br.com.closelook.document.StampDesign;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Registro administrativo de provas: todo carimbo e carimbo de assinatura gerado (desenho, cor e semente, ou seja,
 * a identidade inteira) e toda gravação de fita, com o ID. Se o servidor cair e itens se perderem, o administrador
 * restaura uma cópia exata pelo painel.
 */
public final class EvidenceRegistry extends SavedData {
    public static final String DATA_NAME = "closelook_evidence";

    public record StampEntry(StampDesign design, UUID creator, String creatorName, long createdAt) {
    }

    public static final class RecordingEntry {
        public final UUID id;
        public final int capacityMs;
        public final UUID creator;
        public final String creatorName;
        public final long createdAt;
        @Nullable
        public final UUID copyOf;
        public int lengthMs;
        public String label = "";

        public RecordingEntry(UUID id, int capacityMs, UUID creator, String creatorName, long createdAt, @Nullable UUID copyOf) {
            this.id = id;
            this.capacityMs = capacityMs;
            this.creator = creator;
            this.creatorName = creatorName;
            this.createdAt = createdAt;
            this.copyOf = copyOf;
        }
    }

    private final Map<UUID, StampEntry> stamps = new LinkedHashMap<>();
    private final Map<UUID, RecordingEntry> recordings = new LinkedHashMap<>();

    public static EvidenceRegistry get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(EvidenceRegistry::load, EvidenceRegistry::new, DATA_NAME);
    }

    public Collection<StampEntry> stamps() {
        return stamps.values();
    }

    public Collection<RecordingEntry> recordings() {
        return recordings.values();
    }

    @Nullable
    public StampEntry stamp(@Nullable UUID id) {
        return id == null ? null : stamps.get(id);
    }

    @Nullable
    public RecordingEntry recording(@Nullable UUID id) {
        return id == null ? null : recordings.get(id);
    }

    public void addStamp(StampDesign d, UUID creator, String name) {
        stamps.put(d.id(), new StampEntry(d, creator, name, System.currentTimeMillis()));
        setDirty();
    }

    public RecordingEntry addRecording(UUID id, CassetteTier tier, @Nullable UUID creator, String name, @Nullable UUID copyOf) {
        RecordingEntry e = new RecordingEntry(id, tier.capacityMs, creator == null ? new UUID(0, 0) : creator, name,
                System.currentTimeMillis(), copyOf);
        recordings.put(id, e);
        setDirty();
        return e;
    }

    public void updateRecording(UUID id, int lengthMs, String label) {
        RecordingEntry e = recordings.get(id);
        if (e == null) return;
        if (e.lengthMs != lengthMs || !e.label.equals(label)) {
            e.lengthMs = lengthMs;
            e.label = label == null ? "" : label;
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag sl = new ListTag();
        for (StampEntry e : stamps.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", e.design().id());
            t.putByteArray("px", e.design().pixels());
            t.putInt("color", e.design().color());
            t.putLong("seed", e.design().seed());
            t.putUUID("by", e.creator());
            t.putString("byName", e.creatorName());
            t.putLong("at", e.createdAt());
            sl.add(t);
        }
        tag.put("stamps", sl);
        ListTag rl = new ListTag();
        for (RecordingEntry e : recordings.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", e.id);
            t.putInt("cap", e.capacityMs);
            t.putUUID("by", e.creator);
            t.putString("byName", e.creatorName);
            t.putLong("at", e.createdAt);
            if (e.copyOf != null) t.putUUID("copyOf", e.copyOf);
            t.putInt("len", e.lengthMs);
            t.putString("label", e.label);
            rl.add(t);
        }
        tag.put("recordings", rl);
        return tag;
    }

    public static EvidenceRegistry load(CompoundTag tag) {
        EvidenceRegistry r = new EvidenceRegistry();
        ListTag sl = tag.getList("stamps", Tag.TAG_COMPOUND);
        for (int i = 0; i < sl.size(); i++) {
            CompoundTag t = sl.getCompound(i);
            if (!t.hasUUID("id")) continue;
            byte[] px = t.getByteArray("px");
            if (!StampDesign.validPixels(px)) continue;
            StampDesign d = new StampDesign(t.getUUID("id"), px, t.getInt("color"), t.getLong("seed"));
            r.stamps.put(d.id(), new StampEntry(d, t.hasUUID("by") ? t.getUUID("by") : new UUID(0, 0), t.getString("byName"), t.getLong("at")));
        }
        ListTag rl = tag.getList("recordings", Tag.TAG_COMPOUND);
        for (int i = 0; i < rl.size(); i++) {
            CompoundTag t = rl.getCompound(i);
            if (!t.hasUUID("id")) continue;
            RecordingEntry e = new RecordingEntry(t.getUUID("id"), t.getInt("cap"), t.hasUUID("by") ? t.getUUID("by") : new UUID(0, 0),
                    t.getString("byName"), t.getLong("at"), t.hasUUID("copyOf") ? t.getUUID("copyOf") : null);
            e.lengthMs = t.getInt("len");
            e.label = t.getString("label");
            r.recordings.put(e.id, e);
        }
        return r;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
