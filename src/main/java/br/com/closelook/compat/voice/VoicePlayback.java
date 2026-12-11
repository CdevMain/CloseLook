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
    public VoiceBridge.Playback play(ServerLevel level, BlockPos pos, Recording rec, int fromMs, int toMs, Runnable onEnd) {
        LocationalAudioChannel channel = api.createLocationalAudioChannel(UUID.randomUUID(), api.fromServerLevel(level),
                api.createPosition(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
        if (channel == null) return null;
        channel.setDistance((float) api.getVoiceChatDistance());
        Mixer mixer = new Mixer(rec.snapshot(), fromMs, toMs);
        OpusEncoder encoder = api.createEncoder();
        AudioPlayer player = api.createAudioPlayer(channel, encoder, mixer);
        player.setOnStopped(() -> {
            mixer.close();
            encoder.close();
            onEnd.run();
        });
        player.startPlaying();
        return player::stopPlaying;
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

        Mixer(Recording.Frame[] frames, int fromMs, int toMs) {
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
