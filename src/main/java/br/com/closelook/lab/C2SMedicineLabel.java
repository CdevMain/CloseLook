package br.com.closelook.lab;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Escreve o rótulo da embalagem que a pessoa está segurando. */
public record C2SMedicineLabel(InteractionHand hand, CompoundTag label) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(hand);
        buf.writeNbt(label);
    }

    public static C2SMedicineLabel decode(FriendlyByteBuf buf) {
        InteractionHand hand = buf.readEnum(InteractionHand.class);
        CompoundTag t = buf.readNbt();
        return new C2SMedicineLabel(hand, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null || p.isSpectator()) return;
        ItemStack s = p.getItemInHand(hand);
        if (s.getItem() instanceof MedicineItem) MedicineItem.one(p, s, x -> MedicineItem.setLabel(x, MedicineItem.Label.load(label), p.getRandom()));
    }
}
