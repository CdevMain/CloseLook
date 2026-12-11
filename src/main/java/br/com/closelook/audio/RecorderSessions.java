package br.com.closelook.audio;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Gravadores gravando agora. A voz chega na thread do Voice Chat: cada quadro recebe o instante na fita pelo
 * relógio (início da sessão + tempo decorrido) e entra numa fila; o bloco esvazia a fila no tick do servidor.
 */
public final class RecorderSessions {
    public record Captured(int timeMs, UUID speaker, int gain, byte[] opus) {
    }

    public static final class Session {
        public final ResourceKey<Level> dimension;
        public final Vec3 center;
        public final long startNanos;
        public final int startMs;
        public final int capacityMs;
        public final Queue<Captured> queue = new ConcurrentLinkedQueue<>();
        /** Limite de quadros na fila (servidor travado não acumula memória sem fim). */
        static final int MAX_QUEUE = 4000;

        Session(ResourceKey<Level> dimension, BlockPos pos, long startNanos, int startMs, int capacityMs) {
            this.dimension = dimension;
            this.center = Vec3.atCenterOf(pos);
            this.startNanos = startNanos;
            this.startMs = startMs;
            this.capacityMs = capacityMs;
        }

        public int nowMs(long nanos) {
            return startMs + (int) ((nanos - startNanos) / 1_000_000L);
        }
    }

    private static final Map<String, Session> ACTIVE = new ConcurrentHashMap<>();

    private RecorderSessions() {
    }

    private static String key(ResourceKey<Level> dim, BlockPos pos) {
        return dim.location() + "@" + pos.asLong();
    }

    public static Session start(ResourceKey<Level> dim, BlockPos pos, int startMs, int capacityMs) {
        Session s = new Session(dim, pos, System.nanoTime(), startMs, capacityMs);
        ACTIVE.put(key(dim, pos), s);
        return s;
    }

    public static void stop(ResourceKey<Level> dim, BlockPos pos) {
        ACTIVE.remove(key(dim, pos));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static int active() {
        return ACTIVE.size();
    }

    /**
     * Volume gravado conforme a distância: inteiro até 4 blocos, depois cai devagar até 35% na borda do alcance
     * (a queda linear até quase zero deixava quem não estava colado no gravador inaudível).
     */
    public static int gain(double distance, double range) {
        double near = Math.min(4, range * 0.25);
        double f = distance <= near ? 1 : 1 - 0.65 * Math.min(1, (distance - near) / Math.max(0.001, range - near));
        return (int) Math.round(255 * f);
    }

    /**
     * Voz de um jogador (thread do Voice Chat). {@code range} é o alcance da voz (sussurro tem alcance menor); o
     * ganho cai com a distância até o gravador, então a gravação soa posicional em relação a ele.
     */
    public static void capture(ResourceKey<Level> dim, Vec3 speakerPos, UUID speaker, byte[] opus, double range) {
        if (ACTIVE.isEmpty() || range <= 0) return;
        long now = System.nanoTime();
        for (Session s : ACTIVE.values()) {
            if (!s.dimension.equals(dim)) continue;
            double d = s.center.distanceTo(speakerPos);
            if (d > range) continue;
            int t = s.nowMs(now);
            if (t >= s.capacityMs || s.queue.size() >= Session.MAX_QUEUE) continue;
            s.queue.add(new Captured(t, speaker, gain(d, range), opus.clone()));
        }
    }
}
