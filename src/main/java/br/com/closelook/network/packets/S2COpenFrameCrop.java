package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.UUID;
import java.util.function.Supplier;

/** Abre a tela de recorte da foto de uma moldura. {@code crop} nulo = ainda sem recorte (centralizado). */
public record S2COpenFrameCrop(UUID frame, UUID document, String image, @Nullable float[] crop) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(frame);
        buf.writeUUID(document);
        buf.writeUtf(image, 64);
        buf.writeBoolean(crop != null);
        if (crop != null) for (float f : crop) buf.writeFloat(f);
    }

    public static S2COpenFrameCrop decode(FriendlyByteBuf buf) {
        UUID f = buf.readUUID(), d = buf.readUUID();
        String img = buf.readUtf(64);
        float[] c = null;
        if (buf.readBoolean()) c = new float[]{buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()};
        return new S2COpenFrameCrop(f, d, img, c);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.screen.FrameCropScreen.open(this));
        ctx.get().setPacketHandled(true);
    }
}
