package br.com.closelook.lore;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Exemplar marcado pela DM (UUID individual gravado no item). Guarda a configuração e o que o servidor
 * observou: histórico de movimentação, última localização e portadores conhecidos.
 */
public final class LoreObject {
    public static final int MAX_EVENTS = 200;
    public static final int DEFAULT_COLOR = 0xFFD24A;

    public enum Importance {
        LOW, MEDIUM, HIGH, CRITICAL;

        public String translationKey() {
            return "closelook.lore.importance." + name().toLowerCase();
        }

        public static Importance byName(String s) {
            for (Importance i : values()) if (i.name().equals(s)) return i;
            return MEDIUM;
        }
    }

    public final UUID id;
    public String name;
    public String description = "";
    public String category = "";
    public Importance importance = Importance.MEDIUM;
    public boolean outline = true;
    public int color = DEFAULT_COLOR;
    public String itemId;
    @Nullable
    public UUID document;
    @Nullable
    public UUID investigation;
    public final long createdAt;
    public final String createdByName;
    public final List<LoreEvent> events = new ArrayList<>();
    /** Jogadores envolvidos na movimentação (id → último nome conhecido). */
    public final Map<UUID, String> involved = new LinkedHashMap<>();
    @Nullable
    public UUID lastHolder;
    public String lastHolderName = "";
    @Nullable
    public LoreEvent lastSeen;

    public LoreObject(UUID id, String name, String itemId, long createdAt, String createdByName) {
        this.id = id;
        this.name = name;
        this.itemId = itemId;
        this.createdAt = createdAt;
        this.createdByName = createdByName;
    }

    /** Registra um evento observado e atualiza última localização/portador. */
    public void record(LoreEvent e) {
        events.add(e);
        while (events.size() > MAX_EVENTS) events.remove(0);
        lastSeen = e;
        if (e.player() != null) {
            involved.put(e.player(), e.playerName());
            // Guardar, largar ou destruir não troca o portador: continua sendo o último jogador que o carregou.
            if (e.kind() != LoreEvent.Kind.DUPLICATE) {
                lastHolder = e.player();
                lastHolderName = e.playerName();
            }
        }
    }

    @Nullable
    public LoreEvent lastEvent() {
        return events.isEmpty() ? null : events.get(events.size() - 1);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putString("desc", description);
        t.putString("cat", category);
        t.putString("imp", importance.name());
        t.putBoolean("outline", outline);
        t.putInt("color", color);
        t.putString("item", itemId);
        if (document != null) t.putUUID("doc", document);
        if (investigation != null) t.putUUID("inv", investigation);
        t.putLong("created", createdAt);
        t.putString("by", createdByName);
        ListTag ev = new ListTag();
        events.forEach(e -> ev.add(e.save()));
        t.put("events", ev);
        ListTag inv = new ListTag();
        involved.forEach((k, v) -> {
            CompoundTag x = new CompoundTag();
            x.putUUID("id", k);
            x.putString("n", v);
            inv.add(x);
        });
        t.put("involved", inv);
        if (lastHolder != null) t.putUUID("holder", lastHolder);
        t.putString("holderName", lastHolderName);
        if (lastSeen != null) t.put("seen", lastSeen.save());
        return t;
    }

    public static LoreObject load(CompoundTag t) {
        LoreObject o = new LoreObject(t.getUUID("id"), t.getString("name"), t.getString("item"), t.getLong("created"), t.getString("by"));
        o.description = t.getString("desc");
        o.category = t.getString("cat");
        o.importance = Importance.byName(t.getString("imp"));
        o.outline = t.getBoolean("outline");
        o.color = t.getInt("color");
        if (t.hasUUID("doc")) o.document = t.getUUID("doc");
        if (t.hasUUID("inv")) o.investigation = t.getUUID("inv");
        ListTag ev = t.getList("events", Tag.TAG_COMPOUND);
        for (int i = 0; i < ev.size(); i++) o.events.add(LoreEvent.load(ev.getCompound(i)));
        ListTag inv = t.getList("involved", Tag.TAG_COMPOUND);
        for (int i = 0; i < inv.size(); i++) o.involved.put(inv.getCompound(i).getUUID("id"), inv.getCompound(i).getString("n"));
        if (t.hasUUID("holder")) o.lastHolder = t.getUUID("holder");
        o.lastHolderName = t.getString("holderName");
        if (t.contains("seen", Tag.TAG_COMPOUND)) o.lastSeen = LoreEvent.load(t.getCompound("seen"));
        return o;
    }
}
