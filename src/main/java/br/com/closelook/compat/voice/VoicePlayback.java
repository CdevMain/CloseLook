package br.com.closelook.compat.voice;

import br.com.closelook.audio.Recording;
import br.com.closelook.audio.VoiceBridge;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Toca uma fita num canal posicional na posição do gravador: a cada 20 ms decodifica os quadros de cada falante
 * daquele instante, aplica o ganho gravado, mistura e entrega ao Voice Chat (que codifica e envia a quem está perto).
 */
final class VoicePlayback implements VoiceBridge.Backend {
    private static final int FRAME = 960; // 20 ms a 48 kHz
    private final VoicechatServerApi api;

    VoicePlayback(VoicechatServerApi api) {
        this.api = api;
    }

    @Override
    public VoiceBridge.Playback play(ServerLevel level, net.minecraft.world.phys.Vec3 at, Recording rec, int fromMs, int toMs, Runnable onEnd) {
        LocationalAudioChannel channel = api.createLocationalAudioChannel(UUID.randomUUID(), api.fromServerLevel(level),
                api.createPosition(at.x, at.y, at.z));
        if (channel == null) return null;
        channel.setDistance((float) api.getVoiceChatDistance());
        Mixer mixer = new Mixer(rec.snapshot(), fromMs, toMs, level.dimension(), at, rec.speakers(), api.getVoiceChatDistance());
        OpusEncoder encoder = api.createEncoder();
        AudioPlayer player = api.createAudioPlayer(channel, encoder, mixer);
        player.setOnStopped(() -> {
            mixer.close();
            encoder.close();
            onEnd.run();
        });
        player.startPlaying();
        return new VoiceBridge.Playback() {
            @Override
            public void stop() {
                player.stopPlaying();
            }

            @Override
            public void move(net.minecraft.world.phys.Vec3 to) {
                mixer.at = to;
                channel.updateLocation(api.createPosition(to.x, to.y, to.z));
            }
        };
    }

    /**
     * Mistura com um buffer por falante: os quadros que já "chegaram" no tempo da fita entram na fila do falante e,
     * a cada 20 ms, sai exatamente um quadro de cada fila. Assim o atraso irregular com que a voz chegou na gravação
     * não vira quadros sobrepostos (som embolado) nem buracos (som picotado).
     */
    private final class Mixer implements Supplier<short[]> {
        /** Mais que isso acumulado (~200 ms) e os quadros mais antigos são descartados para não perder o sincronismo. */
        private static final int MAX_BACKLOG = 10;
        private final Recording.Frame[] frames;
        private final Map<Integer, OpusDecoder> decoders = new HashMap<>();
        private final Map<Integer, java.util.ArrayDeque<Recording.Frame>> queues = new java.util.LinkedHashMap<>();
        private final int toMs;
        private int index;
        private int t;

        private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
        private volatile net.minecraft.world.phys.Vec3 at;
        private final UUID[] voices;
        private final double range;

        Mixer(Recording.Frame[] frames, int fromMs, int toMs, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
              net.minecraft.world.phys.Vec3 at, java.util.List<UUID> speakers, double range) {
            this.dimension = dimension;
            this.at = at;
            this.range = range;
            // na fita que grava esta, cada voz vinda daqui é uma fonte própria (não se mistura com a pessoa falando ao vivo)
            voices = new UUID[speakers.size()];
            for (int i = 0; i < voices.length; i++)
                voices[i] = UUID.nameUUIDFromBytes((at + "|" + speakers.get(i)).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            this.frames = frames;
            this.t = fromMs;
            this.toMs = toMs;
            while (index < frames.length && frames[index].timeMs() < fromMs) index++;
        }

        @Override
        public short[] get() {
            if (t >= toMs && queues.values().stream().allMatch(java.util.ArrayDeque::isEmpty)) return null;
            int end = t + 20;
            while (index < frames.length && frames[index].timeMs() < end) {
                Recording.Frame f = frames[index++];
                var q = queues.computeIfAbsent(f.speaker(), k -> new java.util.ArrayDeque<>());
                q.addLast(f);
                while (q.size() > MAX_BACKLOG) q.pollFirst();
            }
            int[] mix = null;
            for (var e : queues.entrySet()) {
                Recording.Frame f = e.getValue().pollFirst();
                if (f == null) continue;
                // um gravador perto, gravando, também ouve esta fita
                if (br.com.closelook.audio.RecorderSessions.active() > 0 && f.speaker() < voices.length)
                    br.com.closelook.audio.RecorderSessions.capture(dimension, at, voices[f.speaker()], f.opus(), range, f.gain() / 255f);
                OpusDecoder dec = decoders.computeIfAbsent(e.getKey(), k -> api.createDecoder());
                short[] pcm;
                try {
                    pcm = dec.decode(f.opus());
                } catch (RuntimeException ex) {
                    continue;
                }
                if (pcm == null) continue;
                if (mix == null) mix = new int[FRAME];
                float g = f.gain() / 255f;
                for (int i = 0; i < Math.min(FRAME, pcm.length); i++) mix[i] += (int) (pcm[i] * g);
            }
            t = end;
            short[] out = new short[FRAME];
            if (mix != null) for (int i = 0; i < FRAME; i++) out[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, mix[i]));
            return out;
        }

        void close() {
            for (OpusDecoder d : decoders.values()) d.close();
            decoders.clear();
            queues.clear();
        }
    }
}
