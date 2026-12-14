package br.com.closelook.network.packets;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Livro importado: dados do link, andamento da importação, abertura, páginas e mudanças no exemplar. */
public record S2CBook(CompoundTag data) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeNbt(data);
    }

    public static S2CBook decode(FriendlyByteBuf buf) {
        CompoundTag t = buf.readNbt(new NbtAccounter(2_000_000));
        return new S2CBook(t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.book.ClientBooks.receive(data));
        ctx.get().setPacketHandled(true);
    }
}
