package br.com.closelook.network.packets;

import br.com.closelook.network.dto.CharacterView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Ficha de personagem (abrir, atualizar ou miniatura do quadro). */
public record S2CCharacterView(CharacterView view) {
    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
    }

    public static S2CCharacterView decode(FriendlyByteBuf buf) {
        return new S2CCharacterView(CharacterView.read(buf));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.ClientPacketHandler.character(view));
        ctx.get().setPacketHandled(true);
    }
}
