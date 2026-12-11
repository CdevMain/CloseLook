package br.com.closelook.network.packets;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Dados de perguntas para o cliente: lista da investigação, uma pergunta ou o aviso de acerto. */
public record S2CQuestionData(Kind kind, CompoundTag data) {
    public enum Kind {LIST, VIEW, SOLVED}

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeNbt(data);
    }

    public static S2CQuestionData decode(FriendlyByteBuf buf) {
        Kind k = buf.readEnum(Kind.class);
        CompoundTag t = buf.readAnySizeNbt();
        return new S2CQuestionData(k, t == null ? new CompoundTag() : t);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.question.ClientQuestions.handle(kind, data));
        ctx.get().setPacketHandled(true);
    }
}
