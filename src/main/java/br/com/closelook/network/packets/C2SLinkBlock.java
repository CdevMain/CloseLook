package br.com.closelook.network.packets;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.LinkedInvestigationBlockEntity;
import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationStorage;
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
 * Vincula mesa/quadro a uma investigação. Exige ser dono do bloco (ou administrador) e ter
 * EDIT_SETTINGS na investigação escolhida.
 */
public record C2SLinkBlock(AccessContext context, UUID investigationId) {

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeUUID(investigationId);
    }

    public static C2SLinkBlock decode(FriendlyByteBuf buf) {
        return new C2SLinkBlock(AccessContext.read(buf), buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        LinkedInvestigationBlockEntity be = InvestigationAccess.resolveBlock(player, context);
        if (be == null) return;
        if (!be.isBlockOwner(player.getUUID()) && !AdminPermissions.isAdmin(player)) {
            InvestigationAccess.deny(player);
            return;
        }
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (!PermissionManager.has(storage, inv, player, InvestigationPermission.EDIT_SETTINGS)) {
            InvestigationAccess.deny(player);
            return;
        }
        if (!br.com.closelook.core.BlockLinks.linkable(inv, be)) {
            // Já vinculada a uma mesa ou quadro de outro jogador: só pode ser acessada por lá.
            player.displayClientMessage(Component.translatable("closelook.message.linked_elsewhere"), true);
            return;
        }
        br.com.closelook.core.BlockLinks.link(storage, be, inv);
        if (be instanceof InvestigationBoardBlockEntity board) board.refreshFill();
        player.displayClientMessage(Component.translatable("closelook.message.linked", inv.name()), true);
        if (context.source() == AccessContext.Source.BOARD) InvestigationAccess.sendBoard(player, inv.id(), context, false);
        else InvestigationAccess.sendView(player, inv.id(), context);
    }
}
