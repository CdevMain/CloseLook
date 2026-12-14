package br.com.closelook.carry;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Tentar ({@code set} falso) ou trocar a senha de uma maleta. */
public record C2SCaseCode(BlockPos pos, boolean set, String code) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(set);
        buf.writeUtf(code, 4);
    }

    public static C2SCaseCode decode(FriendlyByteBuf buf) {
        return new C2SCaseCode(buf.readBlockPos(), buf.readBoolean(), buf.readUtf(4));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null || p.isSpectator() || !p.level().isLoaded(pos) || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64
                || !(p.level().getBlockEntity(pos) instanceof CaseBlockEntity be)) return;
        if (set) {
            if (be.setCode(code)) p.displayClientMessage(Component.translatable(code.isEmpty() ? "closelook.case.code.off" : "closelook.case.code.on"), true);
        } else if (!be.tryCode(p, code)) p.displayClientMessage(Component.translatable("closelook.case.code.wrong"), true);
    }
}
