package br.com.closelook.investigation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Registro do histórico de alterações de uma investigação. */
public record HistoryEntry(long time, UUID actor, String actorName, String action, String detail) {

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("t", time);
        if (actor != null) t.putUUID("a", actor);
        t.putString("n", actorName);
        t.putString("act", action);
        t.putString("d", detail);
        return t;
    }

    public static HistoryEntry load(CompoundTag t) {
        return new HistoryEntry(t.getLong("t"), t.hasUUID("a") ? t.getUUID("a") : null, t.getString("n"),
                t.getString("act"), t.getString("d"));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeLong(time);
        buf.writeUtf(actorName);
        buf.writeUtf(action);
        buf.writeUtf(detail);
    }

    public static HistoryEntry read(FriendlyByteBuf buf) {
        return new HistoryEntry(buf.readLong(), null, buf.readUtf(), buf.readUtf(), buf.readUtf());
    }
}
