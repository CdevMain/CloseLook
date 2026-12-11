package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.core.SharingService;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Pesquisa de nomes para convite; só responde a quem pode convidar nessa investigação. */
public record C2SSearchPlayers(UUID investigationId, String query) {
    public static final int MAX_QUERY = 16;

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUtf(query, MAX_QUERY);
    }

    public static C2SSearchPlayers decode(FriendlyByteBuf buf) {
        return new C2SSearchPlayers(buf.readUUID(), buf.readUtf(MAX_QUERY));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            InvestigationStorage storage = InvestigationStorage.get(player.server);
            Investigation inv = storage.get(investigationId);
            if (PermissionManager.has(storage, inv, player, InvestigationPermission.INVITE))
                NetworkHandler.sendTo(player, new S2CPlayerSearch(investigationId, query,
                        SharingService.search(player.server, inv, player.getUUID(), query)));
        }
        ctx.get().setPacketHandled(true);
    }
}
