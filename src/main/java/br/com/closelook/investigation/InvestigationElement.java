package br.com.closelook.investigation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * Elemento inserido no quadro. A posição/dimensão é visual; as relações referenciam o UUID
 * do elemento e independem da posição. {@code data} guarda a referência ao conteúdo
 * (UUID de documento, ficha, item serializado...) e nunca imagens inteiras.
 */
public final class InvestigationElement {
    public enum DisplayMode {COMPACT, FIXED}

    private final UUID id;
    private final ElementType type;
    private String title;
    private float x, y, width, height;
    private float rotation;
    private float scale = 1f;
    private DisplayMode displayMode = DisplayMode.COMPACT;
    private String category = "";
    private UUID groupId;
    private CompoundTag data;
    private final UUID createdBy;
    private final long createdAt;
    /** Aumenta a cada edição de conteúdo; detecta edições concorrentes do mesmo elemento. */
    private int version;

    public InvestigationElement(UUID id, ElementType type, String title, float x, float y, float width, float height,
                                CompoundTag data, UUID createdBy, long createdAt) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.data = data == null ? new CompoundTag() : data;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public UUID id() { return id; }
    public ElementType type() { return type; }
    public String title() { return title; }
    public void setTitle(String title) { this.title = title; }
    public float x() { return x; }
    public float y() { return y; }
    public float width() { return width; }
    public float height() { return height; }
    public void setPosition(float x, float y) { this.x = x; this.y = y; }
    public void setSize(float w, float h) { this.width = w; this.height = h; }
    public float rotation() { return rotation; }
    public void setRotation(float r) { this.rotation = r; }
    public float scale() { return scale; }
    public void setScale(float s) { this.scale = s; }
    public DisplayMode displayMode() { return displayMode; }
    public void setDisplayMode(DisplayMode m) { this.displayMode = m; }
    public String category() { return category; }
    public void setCategory(String c) { this.category = c == null ? "" : c; }
    public UUID groupId() { return groupId; }
    public void setGroupId(UUID g) { this.groupId = g; }
    public CompoundTag data() { return data; }
    public void setData(CompoundTag d) { this.data = d == null ? new CompoundTag() : d; }
    public UUID createdBy() { return createdBy; }
    public long createdAt() { return createdAt; }
    public int version() { return version; }
    public void bumpVersion() { version++; }

    /** Centro do elemento em coordenadas do quadro. */
    public float centerX() { return x + width / 2f; }
    public float centerY() { return y + height / 2f; }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("id", id);
        t.putString("type", type.name());
        t.putString("title", title);
        t.putFloat("x", x);
        t.putFloat("y", y);
        t.putFloat("w", width);
        t.putFloat("h", height);
        t.putFloat("rot", rotation);
        t.putFloat("scale", scale);
        t.putString("mode", displayMode.name());
        t.putString("cat", category);
        if (groupId != null) t.putUUID("group", groupId);
        t.put("data", data);
        if (createdBy != null) t.putUUID("by", createdBy);
        t.putLong("at", createdAt);
        t.putInt("ver", version);
        return t;
    }

    public static InvestigationElement load(CompoundTag t) {
        InvestigationElement e = new InvestigationElement(t.getUUID("id"), ElementType.byName(t.getString("type")),
                t.getString("title"), t.getFloat("x"), t.getFloat("y"), t.getFloat("w"), t.getFloat("h"),
                t.getCompound("data"), t.hasUUID("by") ? t.getUUID("by") : null, t.getLong("at"));
        e.rotation = t.getFloat("rot");
        e.scale = t.contains("scale") ? t.getFloat("scale") : 1f;
        try {
            e.displayMode = DisplayMode.valueOf(t.getString("mode"));
        } catch (IllegalArgumentException ignored) {
            e.displayMode = DisplayMode.COMPACT;
        }
        e.category = t.getString("cat");
        e.groupId = t.hasUUID("group") ? t.getUUID("group") : null;
        e.version = t.getInt("ver");
        return e;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeNbt(save());
    }

    public static InvestigationElement read(FriendlyByteBuf buf) {
        CompoundTag t = buf.readAnySizeNbt();
        return load(t == null ? new CompoundTag() : t);
    }
}
