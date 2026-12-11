package br.com.closelook.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * Por onde o jogador abre uma pasta: dentro de um Arquivo (posição do bloco + pasta) ou pelo item
 * de pasta num slot do próprio inventário. O servidor revalida a cada pedido.
 */
public record FolderContext(Kind kind, BlockPos pos, UUID folderId, int slot) {
    public enum Kind {BLOCK, ITEM}

    public static FolderContext block(BlockPos pos, UUID folder) {
        return new FolderContext(Kind.BLOCK, pos, folder, -1);
    }

    public static FolderContext item(int slot) {
        return new FolderContext(Kind.ITEM, null, null, slot);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        if (kind == Kind.BLOCK) {
            buf.writeBlockPos(pos);
            buf.writeUUID(folderId);
        } else buf.writeVarInt(slot);
    }

    public static FolderContext read(FriendlyByteBuf buf) {
        Kind k = buf.readEnum(Kind.class);
        return k == Kind.BLOCK ? block(buf.readBlockPos(), buf.readUUID()) : item(buf.readVarInt());
    }
}
