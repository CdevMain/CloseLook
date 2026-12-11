package br.com.closelook.network.packets;

import br.com.closelook.client.ClientPacketHandler;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.dto.InvestigationSummary;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Lista de investigações próprias e compartilhadas do jogador. {@code linkMode}: escolher para vincular a um bloco. */
public record S2CInvestigationList(AccessContext context, boolean linkMode, int used, int limit,
                                   List<InvestigationSummary> owned, List<InvestigationSummary> shared,
                                   int pendingInvites) {

    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeBoolean(linkMode);
        buf.writeVarInt(used);
        buf.writeVarInt(limit);
        buf.writeCollection(owned, (b, s) -> s.write(b));
        buf.writeCollection(shared, (b, s) -> s.write(b));
        buf.writeVarInt(pendingInvites);
    }

    public static S2CInvestigationList decode(FriendlyByteBuf buf) {
        return new S2CInvestigationList(AccessContext.read(buf), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                buf.readList(InvestigationSummary::read), buf.readList(InvestigationSummary::read), buf.readVarInt());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandler.openList(this));
        ctx.get().setPacketHandled(true);
    }
}
