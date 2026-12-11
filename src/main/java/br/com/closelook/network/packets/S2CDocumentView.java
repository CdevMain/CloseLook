package br.com.closelook.network.packets;

import br.com.closelook.network.dto.DocumentView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record S2CDocumentView(DocumentView view) {
    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
    }

    public static S2CDocumentView decode(FriendlyByteBuf buf) {
        return new S2CDocumentView(DocumentView.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.document(view));
        ctx.get().setPacketHandled(true);
    }
}
