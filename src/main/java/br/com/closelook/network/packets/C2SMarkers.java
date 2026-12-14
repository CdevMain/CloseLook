package br.com.closelook.network.packets;

import br.com.closelook.core.Markers;
import br.com.closelook.network.NetworkHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Abriu a grade de marcas: quais PNGs há na pasta agora? */
public record C2SMarkers() {
    private static List<Markers.Marker> last = List.of();
    private static long at = -1;

    public void encode(FriendlyByteBuf buf) {
    }

    public static C2SMarkers decode(FriendlyByteBuf buf) {
        return new C2SMarkers();
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null) return;
        // muita gente abrindo ao mesmo tempo não relê a pasta toda hora
        long now = System.currentTimeMillis();
        if (now - at > 1500 || last.stream().anyMatch(m -> !Markers.has(m.hash()))) {
            last = Markers.scan(p.server);
            at = now;
        }
        NetworkHandler.sendTo(p, new S2CMarkers(last));
    }
}
