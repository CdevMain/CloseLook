package br.com.closelook.network.packets;

import br.com.closelook.network.dto.FolderView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record S2CFolderView(FolderView view) {
    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
    }

    public static S2CFolderView decode(FriendlyByteBuf buf) {
        return new S2CFolderView(FolderView.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.folder(view));
        ctx.get().setPacketHandled(true);
    }
}
