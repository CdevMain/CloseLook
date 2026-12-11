package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.InvestigationSync;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Atualiza nome/descrição. {@code expectedRevision} evita sobrescrever silenciosamente uma
 * alteração feita por outro jogador nesse meio tempo.
 */
public record C2SUpdateInvestigationInfo(UUID investigationId, long expectedRevision, String name, String description,
                                         AccessContext context) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeLong(expectedRevision);
        buf.writeUtf(name, Investigation.MAX_NAME * 4);
        buf.writeUtf(description, Investigation.MAX_DESCRIPTION * 4);
        context.write(buf);
    }

    public static C2SUpdateInvestigationInfo decode(FriendlyByteBuf buf) {
        return new C2SUpdateInvestigationInfo(buf.readUUID(), buf.readLong(), buf.readUtf(Investigation.MAX_NAME * 4),
                buf.readUtf(Investigation.MAX_DESCRIPTION * 4), AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (!PermissionManager.has(storage, inv, player, InvestigationPermission.EDIT_SETTINGS)) {
            InvestigationAccess.deny(player);
            return;
        }
        AccessContext effective = context.isBlock() && InvestigationAccess.resolveBlock(player, context) == null
                ? AccessContext.RECORDER : context;
        if (inv.revision() != expectedRevision) {
            player.displayClientMessage(Component.translatable("closelook.message.conflict"), true);
        } else if (!InvestigationManager.updateInfo(storage, inv, player.getUUID(), player.getGameProfile().getName(), name, description)) {
            player.displayClientMessage(Component.translatable("closelook.message.invalid_name"), true);
        } else {
            player.displayClientMessage(Component.translatable("closelook.message.saved"), true);
            InvestigationSync.changed(player.server, inv.id());
        }
        InvestigationAccess.sendView(player, inv.id(), effective);
    }
}
