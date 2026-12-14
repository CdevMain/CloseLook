package br.com.closelook.network.packets;

import br.com.closelook.document.PaperIcon;
import br.com.closelook.item.PaperIconItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** O desenho feito no papelzinho da mão. */
public record C2SPaperIcon(InteractionHand hand, byte[] pixels) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(hand);
        buf.writeByteArray(pixels);
    }

    public static C2SPaperIcon decode(FriendlyByteBuf buf) {
        return new C2SPaperIcon(buf.readEnum(InteractionHand.class), buf.readByteArray(PaperIcon.LENGTH));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null && !p.isSpectator()) PaperIconItem.draw(p, p.getItemInHand(hand), pixels);
    }
}
