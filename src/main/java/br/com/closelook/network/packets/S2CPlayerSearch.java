package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.dto.PlayerMatch;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Resultados da pesquisa de jogadores para convite. */
public record S2CPlayerSearch(UUID investigationId, String query, List<PlayerMatch> results) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUtf(query, 64);
        buf.writeCollection(results, (b, m) -> m.write(b));
    }

    public static S2CPlayerSearch decode(FriendlyByteBuf buf) {
        return new S2CPlayerSearch(buf.readUUID(), buf.readUtf(64), buf.readList(PlayerMatch::read));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.searchResults(this));
        ctx.get().setPacketHandled(true);
    }
}
