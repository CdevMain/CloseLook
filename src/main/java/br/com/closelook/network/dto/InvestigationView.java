package br.com.closelook.network.dto;

import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.HistoryEntry;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Visão de uma investigação enviada a um jogador autorizado. */
public record InvestigationView(UUID id, String name, String description, String ownerName, String roleKey,
                                long createdAt, long modifiedAt, long revision, boolean archived, boolean locked,
                                EnumSet<InvestigationPermission> permissions, List<MemberLine> members,
                                Map<ElementType, Integer> counts, List<HistoryEntry> history,
                                AccessContext context, boolean canUnlink) {

    public record MemberLine(UUID id, String name, String roleKey) {
    }

    public boolean can(InvestigationPermission p) {
        return permissions.contains(p);
    }

    public int totalElements() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeUtf(name);
        buf.writeUtf(description);
        buf.writeUtf(ownerName);
        buf.writeUtf(roleKey);
        buf.writeLong(createdAt);
        buf.writeLong(modifiedAt);
        buf.writeLong(revision);
        buf.writeBoolean(archived);
        buf.writeBoolean(locked);
        buf.writeEnumSet(permissions, InvestigationPermission.class);
        buf.writeVarInt(members.size());
        for (MemberLine m : members) {
            buf.writeUUID(m.id());
            buf.writeUtf(m.name());
            buf.writeUtf(m.roleKey());
        }
        buf.writeVarInt(counts.size());
        counts.forEach((k, v) -> {
            buf.writeEnum(k);
            buf.writeVarInt(v);
        });
        buf.writeVarInt(history.size());
        history.forEach(h -> h.write(buf));
        context.write(buf);
        buf.writeBoolean(canUnlink);
    }

    public static InvestigationView read(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        String name = buf.readUtf();
        String desc = buf.readUtf();
        String owner = buf.readUtf();
        String role = buf.readUtf();
        long created = buf.readLong();
        long modified = buf.readLong();
        long rev = buf.readLong();
        boolean archived = buf.readBoolean();
        boolean locked = buf.readBoolean();
        EnumSet<InvestigationPermission> perms = buf.readEnumSet(InvestigationPermission.class);
        int mc = buf.readVarInt();
        List<MemberLine> members = new ArrayList<>(mc);
        for (int i = 0; i < mc; i++) members.add(new MemberLine(buf.readUUID(), buf.readUtf(), buf.readUtf()));
        int cc = buf.readVarInt();
        Map<ElementType, Integer> counts = new EnumMap<>(ElementType.class);
        for (int i = 0; i < cc; i++) counts.put(buf.readEnum(ElementType.class), buf.readVarInt());
        int hc = buf.readVarInt();
        List<HistoryEntry> history = new ArrayList<>(hc);
        for (int i = 0; i < hc; i++) history.add(HistoryEntry.read(buf));
        AccessContext ctx = AccessContext.read(buf);
        boolean unlink = buf.readBoolean();
        return new InvestigationView(id, name, desc, owner, role, created, modified, rev, archived, locked, perms,
                members, counts, history, ctx, unlink);
    }
}
