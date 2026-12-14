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
        /** Onde está o aparelho; o que alguém leva anda junto. */
        public volatile Vec3 center;
        public final long startNanos;
        public final int startMs;
        public final int capacityMs;
        public final Queue<Captured> queue = new ConcurrentLinkedQueue<>();
        public final Queue<Recording.Sound> sounds = new ConcurrentLinkedQueue<>();
        /** Toca-discos que já estavam contados como tocando, e a música de cada um. */
        private final Map<BlockPos, String> music = new java.util.HashMap<>();
        /** Sons do mesmo instante: iguais contam uma vez e há um teto (multidões não enchem a fita). */
        private final java.util.Set<String> burst = new java.util.HashSet<>();
        private int burstAt = -1;
        static final int BURST_MS = 50, BURST_MAX = 10;
        /** Limite de quadros na fila (servidor travado não acumula memória sem fim). */
        static final int MAX_QUEUE = 4000;

        Session(ResourceKey<Level> dimension, Vec3 center, long startNanos, int startMs, int capacityMs) {
            this.dimension = dimension;
            this.center = center;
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
        Session s = new Session(dim, Vec3.atCenterOf(pos), System.nanoTime(), startMs, capacityMs);
        ACTIVE.put(key(dim, pos), s);
        return s;
    }

    /** Gravador levado por alguém. */
    public static Session start(UUID player, ResourceKey<Level> dim, Vec3 at, int startMs, int capacityMs) {
        Session s = new Session(dim, at, System.nanoTime(), startMs, capacityMs);
        ACTIVE.put(player.toString(), s);
        return s;
    }

    public static void stop(UUID player) {
        ACTIVE.remove(player.toString());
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
        capture(dim, speakerPos, speaker, opus, range, 1);
    }

    /** {@code loudness}: volume da própria fonte (uma fita tocando já traz o ganho de quando foi gravada). */
    public static void capture(ResourceKey<Level> dim, Vec3 speakerPos, UUID speaker, byte[] opus, double range, float loudness) {
        if (ACTIVE.isEmpty() || range <= 0) return;
        long now = System.nanoTime();
        for (Session s : ACTIVE.values()) {
            if (!s.dimension.equals(dim)) continue;
            double d = s.center.distanceTo(speakerPos);
            if (d > range) continue;
            int t = s.nowMs(now);
            if (t >= s.capacityMs || s.queue.size() >= Session.MAX_QUEUE) continue;
            s.queue.add(new Captured(t, speaker, Math.round(gain(d, range) * loudness), opus.clone()));
        }
    }

    /** Som do ambiente (thread do servidor), com o volume que teria para quem estivesse no lugar do gravador. */
    public static void sound(ResourceKey<Level> dim, Vec3 at, String id, float volume, float pitch, double range) {
        if (ACTIVE.isEmpty() || range <= 0) return;
        long now = System.nanoTime();
        for (Session s : ACTIVE.values()) {
            if (!s.dimension.equals(dim)) continue;
            double d = s.center.distanceTo(at);
            // os cliques do próprio aparelho não entram na fita
            if (d > range || d < 0.05) continue;
            float v = (float) (volume * (1 - d / range));
            int t = s.nowMs(now);
            if (v < 0.02f || t >= s.capacityMs || s.sounds.size() >= Session.MAX_QUEUE) continue;
            if (t - s.burstAt >= Session.BURST_MS || s.burstAt < 0) {
                s.burstAt = t;
                s.burst.clear();
            }
            if (s.burst.size() >= Session.BURST_MAX || !s.burst.add(id)) continue;
            s.sounds.add(new Recording.Sound(t, id, v, pitch));
        }
    }

    /** Toca-discos em {@code pos}: a música que está tocando ("" = parou). */
    public static void music(ResourceKey<Level> dim, BlockPos pos, String song) {
        long now = System.nanoTime();
        double range = 64;
        for (Session s : ACTIVE.values()) {
            if (!s.dimension.equals(dim)) continue;
            double d = s.center.distanceTo(Vec3.atCenterOf(pos));
            String before = s.music.get(pos);
            if (song.equals(before) || song.isEmpty() && before == null || d > range) continue;
            int t = s.nowMs(now);
            if (t >= s.capacityMs) continue;
            if (before != null) s.sounds.add(new Recording.Sound(t, before, 0, 1));
            if (song.isEmpty()) s.music.remove(pos);
            else {
                s.music.put(pos.immutable(), song);
                s.sounds.add(new Recording.Sound(t, song, (float) Math.max(0.05, 1 - d / range), 1));
            }
        }
    }
}
