package br.com.closelook.network.dto;

import br.com.closelook.network.DocContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/**
 * Ficha enviada a quem tem acesso. {@code fields}: campos editáveis (mesmo formato aceito pelo
 * servidor). Os vínculos trazem o título atual e, quando o alvo está no mesmo quadro do contexto,
 * o elemento por onde ele pode ser aberto.
 */
public record CharacterView(UUID id, CompoundTag fields, String ownerName, int revision, long modifiedAt, boolean canEdit,
                            DocContext context, List<Link> relations, List<Link> documents, Mode mode) {
    public enum Mode {OPEN, REFRESH, PREVIEW}

    /** {@code detail}: rótulo da relação ou tipo do documento; {@code element}: elemento no quadro, ou null. */
    public record Link(UUID id, String title, String detail, boolean exists, UUID element) {
        void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(title);
            buf.writeUtf(detail);
            buf.writeBoolean(exists);
            buf.writeBoolean(element != null);
            if (element != null) buf.writeUUID(element);
        }

        static Link read(FriendlyByteBuf buf) {
            return new Link(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readBoolean(), buf.readBoolean() ? buf.readUUID() : null);
        }
    }

    public String name() {
        return fields.getString("name");
    }

    public String photo() {
        return fields.getString("photo");
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeNbt(fields);
        buf.writeUtf(ownerName);
        buf.writeVarInt(revision);
        buf.writeLong(modifiedAt);
        buf.writeBoolean(canEdit);
        context.write(buf);
        buf.writeCollection(relations, (b, l) -> l.write(b));
        buf.writeCollection(documents, (b, l) -> l.write(b));
        buf.writeEnum(mode);
    }

    public static CharacterView read(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        CompoundTag f = buf.readNbt();
        return new CharacterView(id, f == null ? new CompoundTag() : f, buf.readUtf(), buf.readVarInt(), buf.readLong(),
                buf.readBoolean(), DocContext.read(buf), buf.readList(Link::read), buf.readList(Link::read), buf.readEnum(Mode.class));
    }
}
