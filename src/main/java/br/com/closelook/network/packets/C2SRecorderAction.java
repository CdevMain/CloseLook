package br.com.closelook.network.packets;

import br.com.closelook.audio.Cassette;
import br.com.closelook.menu.RecorderMenu;
import br.com.closelook.menu.TapeDeckMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Botões das telas do gravador e da copiadora. Vale só para o menu que o jogador tem aberto (o servidor confere
 * alcance e estado no próprio menu).
 */
public record C2SRecorderAction(int action, String label) {
    /** As teclas do gravador que a pessoa leva: gravar/parar e abrir a tela. Valem sem tela aberta. */
    public static final int WORN_TOGGLE = 20, WORN_OPEN = 21;

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(action);
        buf.writeUtf(label, Cassette.MAX_LABEL * 4);
    }

    public static C2SRecorderAction decode(FriendlyByteBuf buf) {
        return new C2SRecorderAction(buf.readByte(), buf.readUtf(Cassette.MAX_LABEL * 4));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            if (action == WORN_TOGGLE) br.com.closelook.audio.WornRecorder.toggle(p);
            else if (action == WORN_OPEN) RecorderMenu.openWorn(p);
            else if (p.containerMenu instanceof RecorderMenu m && m.stillValid(p)) m.action(p, action, label);
            else if (p.containerMenu instanceof TapeDeckMenu m && m.stillValid(p)) m.action(p, action);
        }
        ctx.get().setPacketHandled(true);
    }
}
