package br.com.closelook.network.dto;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Resumo de investigação enviado ao cliente na tela de seleção. Só é enviado a quem tem acesso. */
public record InvestigationSummary(UUID id, String name, String description, String ownerName, String roleKey,
                                   int elementCount, long modifiedAt, boolean archived) {

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeUtf(name);
        buf.writeUtf(description);
        buf.writeUtf(ownerName);
        buf.writeUtf(roleKey);
        buf.writeVarInt(elementCount);
        buf.writeLong(modifiedAt);
        buf.writeBoolean(archived);
    }

    public static InvestigationSummary read(FriendlyByteBuf buf) {
        return new InvestigationSummary(buf.readUUID(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                buf.readVarInt(), buf.readLong(), buf.readBoolean());
    }
}
