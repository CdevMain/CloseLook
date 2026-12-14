package br.com.closelook.carry;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/** Troca o nome da caixa, bolsa ou maleta: a que está com a tela aberta ou, sem posição, a que está na mão. */
public record C2SCaseName(@Nullable BlockPos pos, String name) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(pos != null);
        if (pos != null) buf.writeBlockPos(pos);
        buf.writeUtf(name, CaseBlockEntity.MAX_NAME);
    }

    public static C2SCaseName decode(FriendlyByteBuf buf) {
        return new C2SCaseName(buf.readBoolean() ? buf.readBlockPos() : null, buf.readUtf(CaseBlockEntity.MAX_NAME));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        ctx.get().setPacketHandled(true);
        if (p == null || p.isSpectator() || !p.getAbilities().mayBuild) return;
        if (pos == null) name(p.getMainHandItem(), name);
        else if (p.containerMenu instanceof CaseMenu m && m.pos.equals(pos) && m.stillValid(p) && p.level().getBlockEntity(pos) instanceof CaseBlockEntity be) be.rename(name);
    }

    /** O nome no item; vazio volta ao de fábrica. */
    public static boolean name(ItemStack s, String name) {
        if (!(s.getItem() instanceof CaseItem)) return false;
        String clean = br.com.closelook.board.BoardRules.clean(name, CaseBlockEntity.MAX_NAME, false);
        if (clean.isBlank()) s.resetHoverName();
        else s.setHoverName(Component.literal(clean));
        return true;
    }
}
