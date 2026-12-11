package br.com.closelook.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/**
 * De onde o jogador está acessando as investigações. Para mesa/quadro, {@code pos} é a posição
 * da parte principal do bloco; o servidor revalida a posição e a distância a cada uso.
 */
public record AccessContext(Source source, BlockPos pos) {
    public enum Source {RECORDER, DESK, BOARD}

    public static final AccessContext RECORDER = new AccessContext(Source.RECORDER, null);

    public boolean isBlock() {
        return pos != null && source != Source.RECORDER;
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(source);
        buf.writeBoolean(pos != null);
        if (pos != null) buf.writeBlockPos(pos);
    }

    public static AccessContext read(FriendlyByteBuf buf) {
        Source s = buf.readEnum(Source.class);
        BlockPos p = buf.readBoolean() ? buf.readBlockPos() : null;
        return new AccessContext(s, p);
    }
}
