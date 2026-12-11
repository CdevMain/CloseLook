package br.com.closelook.network.packets;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record S2CImageUploadResult(int uploadId, boolean ok, String hash, int width, int height, String errorKey) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(uploadId);
        buf.writeBoolean(ok);
        buf.writeUtf(hash);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeUtf(errorKey);
    }

    public static S2CImageUploadResult decode(FriendlyByteBuf buf) {
        return new S2CImageUploadResult(buf.readVarInt(), buf.readBoolean(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf());
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                br.com.closelook.client.document.ClientImages.uploadResult(uploadId, ok, hash, width, height, errorKey));
        ctx.get().setPacketHandled(true);
    }
}
