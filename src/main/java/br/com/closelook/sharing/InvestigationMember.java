package br.com.closelook.sharing;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Participante de uma investigação. As permissões efetivas são
 * (padrões do papel ∪ concedidas) − revogadas, sem nunca incluir permissões exclusivas do proprietário.
 */
public final class InvestigationMember {
    private final UUID playerId;
    private String playerName;
    private InvestigationRole role;
    private final EnumSet<InvestigationPermission> granted = EnumSet.noneOf(InvestigationPermission.class);
    private final EnumSet<InvestigationPermission> revoked = EnumSet.noneOf(InvestigationPermission.class);
    private final long joinedAt;
    private final UUID invitedBy;

    public InvestigationMember(UUID playerId, String playerName, InvestigationRole role, long joinedAt, UUID invitedBy) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.role = role;
        this.joinedAt = joinedAt;
        this.invitedBy = invitedBy;
    }

    public UUID playerId() {
        return playerId;
    }

    public String playerName() {
        return playerName;
    }

    public void setPlayerName(String name) {
        this.playerName = name;
    }

    public InvestigationRole role() {
        return role;
    }

    /** Troca o papel e descarta ajustes individuais, que eram relativos ao papel anterior. */
    public void setRole(InvestigationRole role) {
        this.role = role;
        granted.clear();
        revoked.clear();
    }

    public long joinedAt() {
        return joinedAt;
    }

    public UUID invitedBy() {
        return invitedBy;
    }

    public Set<InvestigationPermission> granted() {
        return granted;
    }

    public Set<InvestigationPermission> revoked() {
        return revoked;
    }

    /** Concede uma permissão extra. Retorna false se a permissão for exclusiva do proprietário. */
    public boolean grant(InvestigationPermission p) {
        if (p.isOwnerOnly()) return false;
        revoked.remove(p);
        if (!role.defaults().contains(p)) granted.add(p);
        return true;
    }

    /** Retira uma permissão específica sem remover o participante. */
    public void revoke(InvestigationPermission p) {
        granted.remove(p);
        if (role.defaults().contains(p)) revoked.add(p);
    }

    public EnumSet<InvestigationPermission> effectivePermissions() {
        EnumSet<InvestigationPermission> set = EnumSet.noneOf(InvestigationPermission.class);
        set.addAll(role.defaults());
        set.addAll(granted);
        set.removeAll(revoked);
        set.removeIf(InvestigationPermission::isOwnerOnly);
        return set;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", playerId);
        t.putString("name", playerName == null ? "" : playerName);
        t.putString("role", role.name());
        t.put("granted", writeSet(granted));
        t.put("revoked", writeSet(revoked));
        t.putLong("joined", joinedAt);
        if (invitedBy != null) t.putUUID("invitedBy", invitedBy);
        return t;
    }

    public static InvestigationMember load(CompoundTag t) {
        InvestigationMember m = new InvestigationMember(t.getUUID("id"), t.getString("name"),
                InvestigationRole.byName(t.getString("role")), t.getLong("joined"),
                t.hasUUID("invitedBy") ? t.getUUID("invitedBy") : null);
        readSet(t.getList("granted", Tag.TAG_STRING), m.granted);
        readSet(t.getList("revoked", Tag.TAG_STRING), m.revoked);
        m.granted.removeIf(InvestigationPermission::isOwnerOnly);
        return m;
    }

    private static ListTag writeSet(Set<InvestigationPermission> set) {
        ListTag l = new ListTag();
        for (InvestigationPermission p : set) l.add(StringTag.valueOf(p.name()));
        return l;
    }

    private static void readSet(ListTag l, Set<InvestigationPermission> out) {
        for (int i = 0; i < l.size(); i++) {
            InvestigationPermission p = InvestigationPermission.byName(l.getString(i));
            if (p != null) out.add(p);
        }
    }
}
