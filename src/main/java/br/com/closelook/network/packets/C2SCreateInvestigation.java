package br.com.closelook.network.packets;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pede a criação de uma investigação. O servidor aplica limite e saneamento. */
public record C2SCreateInvestigation(String name, String description, AccessContext context, boolean linkMode) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(name, Investigation.MAX_NAME * 4);
        buf.writeUtf(description, Investigation.MAX_DESCRIPTION * 4);
        context.write(buf);
        buf.writeBoolean(linkMode);
    }

    public static C2SCreateInvestigation decode(FriendlyByteBuf buf) {
        return new C2SCreateInvestigation(buf.readUtf(Investigation.MAX_NAME * 4), buf.readUtf(Investigation.MAX_DESCRIPTION * 4),
                AccessContext.read(buf), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            InvestigationManager.CreateResult result = InvestigationManager.create(player.server, player.getUUID(),
                    player.getGameProfile().getName(), name, description);
            switch (result.status()) {
                case CREATED -> player.displayClientMessage(
                        Component.translatable("closelook.message.created", result.investigation().name()), true);
                case LIMIT_REACHED -> player.displayClientMessage(Component.translatable("closelook.message.limit_reached"), true);
                case INVALID_NAME -> player.displayClientMessage(Component.translatable("closelook.message.invalid_name"), true);
            }
            boolean validBlock = context.isBlock() && InvestigationAccess.resolveBlock(player, context) != null;
            AccessContext effective = context.isBlock() && !validBlock ? AccessContext.RECORDER : context;
            InvestigationAccess.sendList(player, effective, linkMode && validBlock);
        }
        ctx.get().setPacketHandled(true);
    }
}
