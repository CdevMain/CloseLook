package br.com.closelook.network.packets;

import br.com.closelook.core.AdminService;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Pedido do painel da DM: aba, ação, item selecionado, valor digitado e filtro. O servidor confere se quem
 * pede é administrador antes de qualquer coisa.
 */
public record C2SAdminOp(AdminService.Tab tab, String op, String target, String value, String query) {
    private static final int MAX_VALUE = 8192;

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(tab);
        buf.writeUtf(op, 32);
        buf.writeUtf(target, 128);
        buf.writeUtf(value, MAX_VALUE);
        buf.writeUtf(query, 128);
    }

    public static C2SAdminOp decode(FriendlyByteBuf buf) {
        return new C2SAdminOp(buf.readEnum(AdminService.Tab.class), buf.readUtf(32), buf.readUtf(128), buf.readUtf(MAX_VALUE), buf.readUtf(128));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) AdminService.handle(p, tab, op, target, value, query);
        ctx.get().setPacketHandled(true);
    }
}
