package br.com.closelook.audio;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;

/**
 * Ponte para o Simple Voice Chat sem depender dele: quando o mod está presente, o plugin registra aqui um backend
 * que toca as fitas; sem ele, o gravador funciona (contador, fim de fita, redstone), só sem som de voz.
 */
public final class VoiceBridge {
    public interface Playback {
        void stop();

        /** O aparelho andou. */
        default void move(net.minecraft.world.phys.Vec3 to) {
        }
    }

    public interface Backend {
        /** Toca de {@code fromMs} até {@code toMs} neste ponto; {@code onEnd} roda na thread do áudio. */
        @Nullable
        Playback play(ServerLevel level, net.minecraft.world.phys.Vec3 at, Recording rec, int fromMs, int toMs, Runnable onEnd);
    }

    private static volatile Backend backend;

    private VoiceBridge() {
    }

    public static void set(@Nullable Backend b) {
        backend = b;
    }

    public static boolean available() {
        return backend != null;
    }

    @Nullable
    public static Playback play(ServerLevel level, BlockPos pos, Recording rec, int fromMs, int toMs, Runnable onEnd) {
        return play(level, net.minecraft.world.phys.Vec3.atCenterOf(pos), rec, fromMs, toMs, onEnd);
    }

    @Nullable
    public static Playback play(ServerLevel level, net.minecraft.world.phys.Vec3 at, Recording rec, int fromMs, int toMs, Runnable onEnd) {
        Backend b = backend;
        if (b == null) return null;
        try {
            return b.play(level, at, rec, fromMs, toMs, onEnd);
        } catch (RuntimeException | LinkageError e) {
            com.mojang.logging.LogUtils.getLogger().warn("[CloseLook] falha ao tocar a fita: {}", e.toString());
            return null;
        }
    }
}
