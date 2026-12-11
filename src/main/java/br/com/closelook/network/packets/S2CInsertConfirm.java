package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** O documento de destino de "copiar para…" já tem conteúdo: o cliente pergunta antes de adicionar. */
public record S2CInsertConfirm(int page, int targetSlot, String targetTitle) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(page);
        buf.writeVarInt(targetSlot);
        buf.writeUtf(targetTitle, 256);
    }

    public static S2CInsertConfirm decode(FriendlyByteBuf buf) {
        return new S2CInsertConfirm(buf.readVarInt(), buf.readVarInt(), buf.readUtf(256));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> br.com.closelook.client.document.DocumentScreen.confirmInsert(page, targetSlot, targetTitle)));
        ctx.get().setPacketHandled(true);
    }
}
