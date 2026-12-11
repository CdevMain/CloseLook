package br.com.closelook.sharing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.EnumSet;
import java.util.UUID;

/**
 * Convite pendente para participar de uma investigação. Persistido no servidor até ser aceito,
 * recusado ou cancelado; o jogador convidado pode estar offline ao receber.
 * {@code permissions} é o conjunto inicial de permissões definido por quem convidou.
 */
public final class Invitation {
    private final UUID id;
    private final UUID investigationId;
    private final UUID inviter;
    private final String inviterName;
    private final UUID invitee;
    private final String inviteeName;
    private final InvestigationRole role;
    private final EnumSet<InvestigationPermission> permissions;
    private final long createdAt;

    public Invitation(UUID id, UUID investigationId, UUID inviter, String inviterName, UUID invitee, String inviteeName,
                      InvestigationRole role, EnumSet<InvestigationPermission> permissions, long createdAt) {
        this.id = id;
        this.investigationId = investigationId;
        this.inviter = inviter;
        this.inviterName = inviterName == null ? "" : inviterName;
        this.invitee = invitee;
        this.inviteeName = inviteeName == null ? "" : inviteeName;
        this.role = role;
        this.permissions = EnumSet.copyOf(permissions.isEmpty() ? EnumSet.of(InvestigationPermission.VIEW) : permissions);
        this.permissions.removeIf(InvestigationPermission::isOwnerOnly);
        this.permissions.add(InvestigationPermission.VIEW);
        this.createdAt = createdAt;
    }

    public UUID id() { return id; }
    public UUID investigationId() { return investigationId; }
    public UUID inviter() { return inviter; }
    public String inviterName() { return inviterName; }
    public UUID invitee() { return invitee; }
    public String inviteeName() { return inviteeName; }
    public InvestigationRole role() { return role; }
    public EnumSet<InvestigationPermission> permissions() { return EnumSet.copyOf(permissions); }
    public long createdAt() { return createdAt; }

    /** Cria o participante correspondente, ajustando concessões/revogações em relação ao papel. */
    public InvestigationMember toMember(long now) {
        InvestigationMember m = new InvestigationMember(invitee, inviteeName, role, now, inviter);
        for (InvestigationPermission p : InvestigationPermission.values()) {
            if (p.isOwnerOnly()) continue;
            if (permissions.contains(p)) m.grant(p);
            else m.revoke(p);
        }
        return m;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putUUID("inv", investigationId);
        t.putUUID("inviter", inviter);
        t.putString("inviterName", inviterName);
        t.putUUID("invitee", invitee);
        t.putString("inviteeName", inviteeName);
        t.putString("role", role.name());
        ListTag l = new ListTag();
        for (InvestigationPermission p : permissions) l.add(StringTag.valueOf(p.name()));
        t.put("perms", l);
        t.putLong("created", createdAt);
        return t;
    }

    public static Invitation load(CompoundTag t) {
        EnumSet<InvestigationPermission> perms = EnumSet.noneOf(InvestigationPermission.class);
        ListTag l = t.getList("perms", Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            InvestigationPermission p = InvestigationPermission.byName(l.getString(i));
            if (p != null) perms.add(p);
        }
        return new Invitation(t.getUUID("id"), t.getUUID("inv"), t.getUUID("inviter"), t.getString("inviterName"),
                t.getUUID("invitee"), t.getString("inviteeName"), InvestigationRole.byName(t.getString("role")),
                perms, t.getLong("created"));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(save());
    }

    public static Invitation read(FriendlyByteBuf buf) {
        return load(buf.readNbt());
    }
}
