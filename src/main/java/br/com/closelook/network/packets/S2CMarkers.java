package br.com.closelook.network.packets;

import br.com.closelook.core.Markers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Os marcadores da pasta do servidor; as imagens vêm depois, pelo hash. */
public record S2CMarkers(List<Markers.Marker> list) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeCollection(list, (b, m) -> {
            b.writeUtf(m.name(), 40);
            b.writeUtf(m.hash(), 64);
            b.writeVarInt(m.width());
            b.writeVarInt(m.height());
        });
    }

    public static S2CMarkers decode(FriendlyByteBuf buf) {
        return new S2CMarkers(buf.readList(b -> new Markers.Marker(b.readUtf(40), b.readUtf(64), b.readVarInt(), b.readVarInt())));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.document.DocumentEditorScreen.markers = list);
        ctx.get().setPacketHandled(true);
    }
}
