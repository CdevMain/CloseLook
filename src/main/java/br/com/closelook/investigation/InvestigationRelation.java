package br.com.closelook.investigation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Linha de conexão entre dois elementos. Independe da posição visual dos elementos. */
public final class InvestigationRelation {
    private final UUID id;
    private final UUID from;
    private final UUID to;
    private int color;
    private String relationType;
    private String label;
    private String description;

    public InvestigationRelation(UUID id, UUID from, UUID to, int color, String relationType, String label, String description) {
        this.id = id;
        this.from = from;
        this.to = to;
        this.color = color;
        this.relationType = relationType == null ? "" : relationType;
        this.label = label == null ? "" : label;
        this.description = description == null ? "" : description;
    }

    public UUID id() { return id; }
    public UUID from() { return from; }
    public UUID to() { return to; }
    public int color() { return color; }
    public String relationType() { return relationType; }
    public String label() { return label; }
    public String description() { return description; }

    public void update(int color, String type, String label, String description) {
        this.color = color;
        this.relationType = type == null ? "" : type;
        this.label = label == null ? "" : label;
        this.description = description == null ? "" : description;
    }

    public boolean touches(UUID element) {
        return from.equals(element) || to.equals(element);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putUUID("from", from);
        t.putUUID("to", to);
        t.putInt("color", color);
        t.putString("type", relationType);
        t.putString("label", label);
        t.putString("desc", description);
        return t;
    }

    public static InvestigationRelation load(CompoundTag t) {
        return new InvestigationRelation(t.getUUID("id"), t.getUUID("from"), t.getUUID("to"), t.getInt("color"),
                t.getString("type"), t.getString("label"), t.getString("desc"));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(save());
    }

    public static InvestigationRelation read(FriendlyByteBuf buf) {
        return load(buf.readNbt());
    }
}
