package br.com.closelook.network.packets;

import br.com.closelook.core.LabService;
import br.com.closelook.network.DocContext;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Coletar amostra de uma digital na página aberta (coletor na mão + lupa). O servidor confere tudo. */
public record C2SSampleFingerprint(DocContext context, int page, UUID layer) {
    public void encode(FriendlyByteBuf buf) {
        context.write(buf);
        buf.writeVarInt(page);
        buf.writeUUID(layer);
    }

    public static C2SSampleFingerprint decode(FriendlyByteBuf buf) {
        return new C2SSampleFingerprint(DocContext.read(buf), buf.readVarInt(), buf.readUUID());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p != null) {
            LabService.PrintResult r = LabService.fingerprint(p, context, page, layer);
            if (r != LabService.PrintResult.OK)
                p.displayClientMessage(Component.translatable("closelook.print." + r.name().toLowerCase()).withStyle(ChatFormatting.GRAY), true);
        }
        ctx.get().setPacketHandled(true);
    }
}
