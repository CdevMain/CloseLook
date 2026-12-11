package br.com.closelook.investigation;

import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Investigação persistida no servidor. Existe independentemente de mesas, quadros ou gravadores,
 * que são apenas pontos de acesso. {@code revision} aumenta a cada alteração e é usado para
 * detectar edições concorrentes.
 */
public final class Investigation {
    public static final int MAX_NAME = 48;
    public static final int MAX_DESCRIPTION = 512;
    public static final int MAX_HISTORY = 200;

    private final UUID id;
    private String name;
    private String description;
    private UUID owner;
    private String ownerName;
    private final long createdAt;
    private long modifiedAt;
    private long revision;
    private boolean archived;
    private boolean locked;
    private final Map<UUID, InvestigationMember> members = new LinkedHashMap<>();
    private final Map<UUID, InvestigationElement> elements = new LinkedHashMap<>();
    private final Map<UUID, InvestigationRelation> relations = new LinkedHashMap<>();
    private final Map<UUID, InvestigationGroup> groups = new LinkedHashMap<>();
    private final Deque<HistoryEntry> history = new ArrayDeque<>();
    /** Blocos (mesas e quadros) vinculados: chave do bloco -> dono do bloco. A investigação só é acessada por eles. */
    private final Map<String, UUID> blockLinks = new LinkedHashMap<>();

    public static String blockKey(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, net.minecraft.core.BlockPos pos) {
        return dim.location() + "@" + pos.asLong();
    }

    public Map<String, UUID> blockLinks() {
        return java.util.Collections.unmodifiableMap(blockLinks);
    }

    /** Pode ser vinculada a um bloco deste dono: sem vínculos, ou só com blocos do mesmo dono. */
    public boolean linkableBy(UUID blockOwner, String key) {
        for (var e : blockLinks.entrySet())
            if (!e.getKey().equals(key) && (blockOwner == null || !blockOwner.equals(e.getValue()))) return false;
        return true;
    }

    public void addBlockLink(String key, UUID blockOwner) {
        blockLinks.put(key, blockOwner);
    }

    public boolean removeBlockLink(String key) {
        return blockLinks.remove(key) != null;
    }

    public Investigation(UUID id, String name, String description, UUID owner, String ownerName, long createdAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.owner = owner;
        this.ownerName = ownerName;
        this.createdAt = createdAt;
        this.modifiedAt = createdAt;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public String description() { return description; }
    public UUID owner() { return owner; }
    public String ownerName() { return ownerName; }
    public long createdAt() { return createdAt; }
    public long modifiedAt() { return modifiedAt; }
    public long revision() { return revision; }
    public boolean isArchived() { return archived; }
    public boolean isLocked() { return locked; }

    public void setName(String name) { this.name = name; }
    public void setDescription(String description) { this.description = description; }
    public void setArchived(boolean archived) { this.archived = archived; }
    public void setLocked(boolean locked) { this.locked = locked; }

    public void setOwner(UUID owner, String ownerName) {
        this.owner = owner;
        this.ownerName = ownerName;
    }

    public boolean isOwner(UUID player) {
        return owner.equals(player);
    }

    public Map<UUID, InvestigationMember> members() { return members; }
    public Map<UUID, InvestigationElement> elements() { return elements; }
    public Map<UUID, InvestigationRelation> relations() { return relations; }
    public Map<UUID, InvestigationGroup> groups() { return groups; }

    public Collection<HistoryEntry> history() {
        return Collections.unmodifiableCollection(history);
    }

    public List<HistoryEntry> recentHistory(int max) {
        List<HistoryEntry> out = new java.util.ArrayList<>();
        var it = history.descendingIterator();
        while (it.hasNext() && out.size() < max) out.add(it.next());
        return out;
    }

    /** Marca uma alteração: atualiza data, revisão e histórico. */
    public void touch(long now, UUID actor, String actorName, String action, String detail) {
        modifiedAt = now;
        revision++;
        history.addLast(new HistoryEntry(now, actor, actorName == null ? "" : actorName, action, detail == null ? "" : detail));
        while (history.size() > MAX_HISTORY) history.removeFirst();
    }

    /** Alteração de layout (mover, redimensionar): atualiza revisão e data sem poluir o histórico. */
    public void markModified(long now) {
        modifiedAt = now;
        revision++;
    }

    public boolean hasAccess(UUID player) {
        return isOwner(player) || members.containsKey(player);
    }

    /** Permissões efetivas pelo vínculo do jogador com a investigação (sem considerar administração do servidor). */
    public EnumSet<InvestigationPermission> permissionsOf(UUID player) {
        if (isOwner(player)) return EnumSet.allOf(InvestigationPermission.class);
        InvestigationMember m = members.get(player);
        return m == null ? EnumSet.noneOf(InvestigationPermission.class) : m.effectivePermissions();
    }

    public Map<ElementType, Integer> countByType() {
        Map<ElementType, Integer> map = new EnumMap<>(ElementType.class);
        for (InvestigationElement e : elements.values()) map.merge(e.type(), 1, Integer::sum);
        return map;
    }

    /** Remove um elemento e as relações que o tocam. */
    public boolean removeElement(UUID elementId) {
        if (elements.remove(elementId) == null) return false;
        relations.values().removeIf(r -> r.touches(elementId));
        return true;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putString("desc", description);
        t.putUUID("owner", owner);
        t.putString("ownerName", ownerName);
        t.putLong("created", createdAt);
        t.putLong("modified", modifiedAt);
        t.putLong("rev", revision);
        t.putBoolean("archived", archived);
        t.putBoolean("locked", locked);
        ListTag m = new ListTag();
        members.values().forEach(x -> m.add(x.save()));
        t.put("members", m);
        ListTag e = new ListTag();
        elements.values().forEach(x -> e.add(x.save()));
        t.put("elements", e);
        ListTag r = new ListTag();
        relations.values().forEach(x -> r.add(x.save()));
        t.put("relations", r);
        ListTag g = new ListTag();
        groups.values().forEach(x -> g.add(x.save()));
        t.put("groups", g);
        ListTag h = new ListTag();
        history.forEach(x -> h.add(x.save()));
        t.put("history", h);
        ListTag bl = new ListTag();
        blockLinks.forEach((k, o) -> {
            CompoundTag x = new CompoundTag();
            x.putString("k", k);
            if (o != null) x.putUUID("o", o);
            bl.add(x);
        });
        t.put("blockLinks", bl);
        return t;
    }

    public static Investigation load(CompoundTag t) {
        Investigation inv = new Investigation(t.getUUID("id"), t.getString("name"), t.getString("desc"),
                t.getUUID("owner"), t.getString("ownerName"), t.getLong("created"));
        inv.modifiedAt = t.getLong("modified");
        inv.revision = t.getLong("rev");
        inv.archived = t.getBoolean("archived");
        inv.locked = t.getBoolean("locked");
        ListTag m = t.getList("members", Tag.TAG_COMPOUND);
        for (int i = 0; i < m.size(); i++) {
            InvestigationMember x = InvestigationMember.load(m.getCompound(i));
            inv.members.put(x.playerId(), x);
        }
        ListTag e = t.getList("elements", Tag.TAG_COMPOUND);
        for (int i = 0; i < e.size(); i++) {
            InvestigationElement x = InvestigationElement.load(e.getCompound(i));
            inv.elements.put(x.id(), x);
        }
        ListTag r = t.getList("relations", Tag.TAG_COMPOUND);
        for (int i = 0; i < r.size(); i++) {
            InvestigationRelation x = InvestigationRelation.load(r.getCompound(i));
            inv.relations.put(x.id(), x);
        }
        ListTag g = t.getList("groups", Tag.TAG_COMPOUND);
        for (int i = 0; i < g.size(); i++) {
            InvestigationGroup x = InvestigationGroup.load(g.getCompound(i));
            inv.groups.put(x.id(), x);
        }
        ListTag h = t.getList("history", Tag.TAG_COMPOUND);
        for (int i = 0; i < h.size(); i++) inv.history.addLast(HistoryEntry.load(h.getCompound(i)));
        ListTag bl = t.getList("blockLinks", Tag.TAG_COMPOUND);
        for (int i = 0; i < bl.size(); i++) {
            CompoundTag x = bl.getCompound(i);
            inv.blockLinks.put(x.getString("k"), x.hasUUID("o") ? x.getUUID("o") : null);
        }
        return inv;
    }
}
