package br.com.closelook.network.packets;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Conteúdo de uma aba do painel da DM (só é enviado a administradores). */
public record S2CAdminData(CompoundTag data) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeNbt(data);
    }

    public static S2CAdminData decode(FriendlyByteBuf buf) {
        CompoundTag t = buf.readAnySizeNbt();
        return new S2CAdminData(t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> br.com.closelook.client.admin.AdminScreen.receive(data)));
        ctx.get().setPacketHandled(true);
    }
}
