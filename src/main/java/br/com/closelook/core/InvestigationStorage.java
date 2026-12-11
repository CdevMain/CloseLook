package br.com.closelook.core;

import br.com.closelook.investigation.Investigation;
import br.com.closelook.sharing.Invitation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistência das investigações no mundo (world/data/closelook_investigations.dat).
 * Fica ligada ao Overworld, logo independe de qualquer bloco físico.
 */
public final class InvestigationStorage extends SavedData {
    public static final String DATA_NAME = "closelook_investigations";
    private static final int FORMAT = 2;

    private final Map<UUID, Investigation> investigations = new LinkedHashMap<>();
    private final Map<UUID, PlayerInvestigationData> players = new LinkedHashMap<>();
    private final Map<UUID, Invitation> invitations = new LinkedHashMap<>();

    public static InvestigationStorage get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(InvestigationStorage::load, InvestigationStorage::new, DATA_NAME);
    }

    public Investigation get(UUID id) {
        return id == null ? null : investigations.get(id);
    }

    public Collection<Investigation> all() {
        return investigations.values();
    }

    public void put(Investigation inv) {
        investigations.put(inv.id(), inv);
        setDirty();
    }

    public Investigation remove(UUID id) {
        Investigation removed = investigations.remove(id);
        if (removed != null) {
            invitations.values().removeIf(i -> i.investigationId().equals(id));
            setDirty();
        }
        return removed;
    }

    public Invitation invitation(UUID id) {
        return id == null ? null : invitations.get(id);
    }

    public void putInvitation(Invitation inv) {
        invitations.put(inv.id(), inv);
        setDirty();
    }

    public Invitation removeInvitation(UUID id) {
        Invitation removed = invitations.remove(id);
        if (removed != null) setDirty();
        return removed;
    }

    /** Convites pendentes recebidos pelo jogador. */
    public List<Invitation> invitationsFor(UUID player) {
        List<Invitation> out = new ArrayList<>();
        for (Invitation i : invitations.values()) if (i.invitee().equals(player)) out.add(i);
        return out;
    }

    /** Convites pendentes de uma investigação. */
    public List<Invitation> invitationsOf(UUID investigationId) {
        List<Invitation> out = new ArrayList<>();
        for (Invitation i : invitations.values()) if (i.investigationId().equals(investigationId)) out.add(i);
        return out;
    }

    /** Remove convites cuja investigação já não existe (dados importados ou removidos). */
    public void pruneInvitations() {
        if (invitations.values().removeIf(i -> !investigations.containsKey(i.investigationId()))) setDirty();
    }

    public List<Investigation> ownedBy(UUID player) {
        List<Investigation> out = new ArrayList<>();
        for (Investigation i : investigations.values()) if (i.isOwner(player)) out.add(i);
        return out;
    }

    public List<Investigation> sharedWith(UUID player) {
        List<Investigation> out = new ArrayList<>();
        for (Investigation i : investigations.values())
            if (!i.isOwner(player) && i.members().containsKey(player)) out.add(i);
        return out;
    }

    public PlayerInvestigationData player(UUID id) {
        return players.computeIfAbsent(id, PlayerInvestigationData::new);
    }

    /** Consulta sem criar registro (diferente de {@link #player(UUID)}). */
    public PlayerInvestigationData findPlayer(UUID id) {
        return players.get(id);
    }

    public Collection<PlayerInvestigationData> players() {
        return players.values();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("format", FORMAT);
        ListTag inv = new ListTag();
        for (Investigation i : investigations.values()) inv.add(i.save());
        tag.put("investigations", inv);
        ListTag pl = new ListTag();
        for (PlayerInvestigationData p : players.values()) pl.add(p.save());
        tag.put("players", pl);
        ListTag iv = new ListTag();
        for (Invitation i : invitations.values()) iv.add(i.save());
        tag.put("invitations", iv);
        return tag;
    }

    public static InvestigationStorage load(CompoundTag tag) {
        InvestigationStorage s = new InvestigationStorage();
        ListTag inv = tag.getList("investigations", Tag.TAG_COMPOUND);
        for (int i = 0; i < inv.size(); i++) {
            Investigation x = Investigation.load(inv.getCompound(i));
            s.investigations.put(x.id(), x);
        }
        ListTag pl = tag.getList("players", Tag.TAG_COMPOUND);
        for (int i = 0; i < pl.size(); i++) {
            PlayerInvestigationData p = PlayerInvestigationData.load(pl.getCompound(i));
            s.players.put(p.playerId(), p);
        }
        ListTag iv = tag.getList("invitations", Tag.TAG_COMPOUND);
        for (int i = 0; i < iv.size(); i++) {
            Invitation x = Invitation.load(iv.getCompound(i));
            if (s.investigations.containsKey(x.investigationId())) s.invitations.put(x.id(), x);
        }
        return s;
    }

    /** Gravação atômica com cópia da versão anterior (ver {@link br.com.closelook.core.SafeData}). */
    @Override
    public void save(java.io.File file) {
        br.com.closelook.core.SafeData.write(this, file);
    }
}
