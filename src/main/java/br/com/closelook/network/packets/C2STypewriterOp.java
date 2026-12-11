package br.com.closelook.network.packets;

import br.com.closelook.block.TypewriterBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Botões do editor aberto pela máquina de escrever: concluir (a folha sai) ou página nova (sai e entra outra). */
public record C2STypewriterOp(BlockPos pos, boolean newPage) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(newPage);
    }

    public static C2STypewriterOp decode(FriendlyByteBuf buf) {
        return new C2STypewriterOp(buf.readBlockPos(), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) TypewriterBlock.finish(p, pos, newPage);
        ctx.get().setPacketHandled(true);
    }
}
