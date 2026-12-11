package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.dto.InvestigationView;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Abre (ou atualiza) a interface de uma investigação no cliente autorizado. */
public record S2COpenInvestigation(InvestigationView view, boolean refresh) {

    public void encode(FriendlyByteBuf buf) {
        view.write(buf);
        buf.writeBoolean(refresh);
    }

    public static S2COpenInvestigation decode(FriendlyByteBuf buf) {
        return new S2COpenInvestigation(InvestigationView.read(buf), buf.readBoolean());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openInvestigation(view, refresh));
        ctx.get().setPacketHandled(true);
    }
}
