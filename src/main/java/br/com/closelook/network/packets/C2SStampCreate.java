package br.com.closelook.network.packets;

import br.com.closelook.document.StampDesign;
import br.com.closelook.item.StampItem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.security.SecureRandom;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Gera o carimbo que está na mão: o servidor valida o desenho e a cor, cria o UUID e sorteia a semente da
 * identidade (o cliente nunca escolhe a semente, então ninguém reproduz a identidade de outro carimbo).
 */
public record C2SStampCreate(InteractionHand hand, byte[] pixels, int color) {
    private static final SecureRandom RANDOM = new SecureRandom();

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(hand);
        buf.writeByteArray(pixels);
        buf.writeInt(color);
    }

    public static C2SStampCreate decode(FriendlyByteBuf buf) {
        return new C2SStampCreate(buf.readEnum(InteractionHand.class), buf.readByteArray(StampDesign.MAX_PIXELS), buf.readInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            ItemStack stack = p.getItemInHand(hand);
            if (!(stack.getItem() instanceof StampItem) || StampDesign.of(stack) != null) {
                p.displayClientMessage(Component.translatable("closelook.stamp.not_blank"), true);
            } else if (!StampDesign.validPixels(pixels) || !StampDesign.validColor(color)
                    || pixels.length != ((StampItem) stack.getItem()).shape().length()) {
                p.displayClientMessage(Component.translatable("closelook.stamp.invalid", StampDesign.MIN_INK), true);
            } else {
                if (stack.getCount() > 1) {
                    // Só um carimbo da pilha recebe o desenho; o resto continua em branco.
                    ItemStack rest = stack.split(stack.getCount() - 1);
                    if (!p.getInventory().add(rest)) p.drop(rest, false);
                }
                StampDesign created = new StampDesign(UUID.randomUUID(), pixels.clone(), color & 0xFFFFFF, RANDOM.nextLong());
                created.write(stack);
                br.com.closelook.core.EvidenceRegistry.get(p.server).addStamp(created, p.getUUID(), p.getGameProfile().getName());
                p.displayClientMessage(Component.translatable("closelook.stamp.created", StampDesign.of(stack).serial()), true);
            }
        }
        ctx.get().setPacketHandled(true);
    }
}
