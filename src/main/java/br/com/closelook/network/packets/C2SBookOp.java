package br.com.closelook.network.packets;

import br.com.closelook.core.BookService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Pedido sobre um livro importado (ler o link, importar, abrir, riscar, marcar, arrancar); tudo é conferido no servidor. */
public record C2SBookOp(CompoundTag args) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeNbt(args);
    }

    public static C2SBookOp decode(FriendlyByteBuf buf) {
        CompoundTag t = buf.readNbt(new NbtAccounter(8192));
        return new C2SBookOp(t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) BookService.handle(p, args);
        ctx.get().setPacketHandled(true);
    }
}
