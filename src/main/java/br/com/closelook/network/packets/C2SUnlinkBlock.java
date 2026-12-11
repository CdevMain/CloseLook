package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationStorage;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.LinkedInvestigationBlockEntity;
import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Remove o vínculo do bloco. A investigação continua existindo. */
public record C2SUnlinkBlock(AccessContext context) {

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
    }

    public static C2SUnlinkBlock decode(FriendlyByteBuf buf) {
        return new C2SUnlinkBlock(AccessContext.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            LinkedInvestigationBlockEntity be = InvestigationAccess.resolveBlock(player, context);
            if (be != null) {
                if (be.isBlockOwner(player.getUUID()) || AdminPermissions.isAdmin(player)) {
                    br.com.closelook.core.BlockLinks.unlink(InvestigationStorage.get(player.server), be);
                    if (be instanceof InvestigationBoardBlockEntity board) board.refreshFill();
                    player.displayClientMessage(Component.translatable("closelook.message.unlinked"), true);
                    InvestigationAccess.sendList(player, context, true);
                } else {
                    InvestigationAccess.deny(player);
                }
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
