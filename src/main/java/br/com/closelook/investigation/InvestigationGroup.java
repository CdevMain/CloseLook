package br.com.closelook.investigation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Agrupamento visual de elementos do quadro (área nomeada e colorida). */
public final class InvestigationGroup {
    private final UUID id;
    private String name;
    private int color;

    public InvestigationGroup(UUID id, String name, int color) {
        this.id = id;
        this.name = name == null ? "" : name;
        this.color = color;
    }

    public UUID id() { return id; }
    public String name() { return name; }
    public int color() { return color; }
    public void setName(String name) { this.name = name == null ? "" : name; }
    public void setColor(int color) { this.color = color; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("name", name);
        t.putInt("color", color);
        return t;
    }

    public static InvestigationGroup load(CompoundTag t) {
        return new InvestigationGroup(t.getUUID("id"), t.getString("name"), t.getInt("color"));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(save());
    }

    public static InvestigationGroup read(FriendlyByteBuf buf) {
        return load(buf.readNbt());
    }
}
