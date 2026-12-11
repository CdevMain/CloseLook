package br.com.closelook.network.dto;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/**
 * Conteúdo visível de um Arquivo: as pastas guardadas. Nome e quantidade só aparecem para quem pode
 * consultar a pasta; as demais aparecem como "pasta privada".
 */
public record ArchiveView(BlockPos pos, List<Line> folders, int max, boolean hasBlankFolder) {
    public record Line(UUID id, String name, String owner, int count, boolean canOpen, boolean canEdit) {
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeCollection(folders, (b, l) -> {
            b.writeUUID(l.id());
            b.writeUtf(l.name());
            b.writeUtf(l.owner());
            b.writeVarInt(l.count());
            b.writeBoolean(l.canOpen());
            b.writeBoolean(l.canEdit());
        });
        buf.writeVarInt(max);
        buf.writeBoolean(hasBlankFolder);
    }

    public static ArchiveView read(FriendlyByteBuf buf) {
        return new ArchiveView(buf.readBlockPos(), buf.readList(b -> new Line(b.readUUID(), b.readUtf(), b.readUtf(), b.readVarInt(),
                b.readBoolean(), b.readBoolean())), buf.readVarInt(), buf.readBoolean());
    }
}
