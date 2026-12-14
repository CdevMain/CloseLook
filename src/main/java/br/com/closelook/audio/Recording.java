package br.com.closelook.audio;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Áudio de uma fita: quadros Opus (20 ms) de cada voz captada, com o instante na fita, o falante e o ganho pela
 * distância até o gravador. Só cresce (nunca grava por cima): {@link #append} rejeita quadros antes do fim atual
 * da sessão e depois da capacidade. Acesso sincronizado: a reprodução lê em outra thread.
 */
public final class Recording {
    public static final int MAGIC = 0x434C5243; // "CLRC"
    /** 2: os sons do ambiente, depois dos quadros de voz. Fitas da versão 1 continuam tocando. */
    private static final int VERSION = 2;
    /** Teto de bytes de áudio por fita (20 min de várias vozes cabem com folga). */
    public static final int MAX_BYTES = 48 * 1024 * 1024;
    public static final int MAX_SPEAKERS = 64;

    public record Frame(int timeMs, int speaker, int gain, byte[] opus) {
    }

    /** Som do ambiente: o nome dele, o volume já com a distância até o gravador (0 = esse som parou) e o tom. */
    public record Sound(int timeMs, String id, float volume, float pitch) {
    }

    /** Teto de sons por fita (cerca de 50 por segundo na fita grande). */
    public static final int MAX_SOUNDS = 60_000;

    private final UUID id;
    private final int capacityMs;
    private int lengthMs;
    private long bytes;
    private final List<UUID> speakers = new ArrayList<>();
    private final List<Frame> frames = new ArrayList<>();
    private final List<Sound> sounds = new ArrayList<>();
    private boolean dirty;

    public Recording(UUID id, int capacityMs) {
        this.id = id;
        this.capacityMs = capacityMs;
    }

    public UUID id() {
        return id;
    }

    public int capacityMs() {
        return capacityMs;
    }

    public synchronized int lengthMs() {
        return lengthMs;
    }

    public synchronized int frameCount() {
        return frames.size();
    }

    public synchronized long bytes() {
        return bytes;
    }

    public synchronized List<UUID> speakers() {
        return List.copyOf(speakers);
    }

    synchronized boolean dirty() {
        return dirty;
    }

    synchronized void touch() {
        dirty = true;
    }

    synchronized void clean() {
        dirty = false;
    }

    /** Índice do falante (criando, até o limite); -1 se a fita já tem falantes demais. */
    private int speaker(UUID who) {
        int i = speakers.indexOf(who);
        if (i >= 0) return i;
        if (speakers.size() >= MAX_SPEAKERS) return -1;
        speakers.add(who);
        return speakers.size() - 1;
    }

    /** Acrescenta um quadro; falso se estiver fora do trecho gravável ou acima do teto. */
    public synchronized boolean append(int timeMs, UUID who, int gain, byte[] opus, int sessionStartMs) {
        if (timeMs < sessionStartMs || timeMs >= capacityMs || opus == null || opus.length == 0 || opus.length > 1024) return false;
        if (bytes + opus.length > MAX_BYTES) return false;
        int s = speaker(who);
        if (s < 0) return false;
        frames.add(new Frame(timeMs, s, Math.max(0, Math.min(255, gain)), opus.clone()));
        bytes += opus.length;
        dirty = true;
        return true;
    }

    /** Guarda um som do ambiente; as mesmas regras de trecho e capacidade dos quadros de voz. */
    public synchronized boolean appendSound(int timeMs, String sound, float volume, float pitch, int sessionStartMs) {
        if (timeMs < sessionStartMs || timeMs >= capacityMs || sounds.size() >= MAX_SOUNDS || sound.isEmpty() || sound.length() > 200) return false;
        sounds.add(new Sound(timeMs, sound, Math.max(0, Math.min(1, volume)), Math.max(0, Math.min(4, pitch))));
        dirty = true;
        return true;
    }

    public synchronized int soundCount() {
        return sounds.size();
    }

    /** Sons do ambiente em ordem de tempo. */
    public synchronized Sound[] sounds() {
        Sound[] out = sounds.toArray(new Sound[0]);
        java.util.Arrays.sort(out, java.util.Comparator.comparingInt(Sound::timeMs));
        return out;
    }

    /** Fim do trecho gravado (o silêncio também ocupa fita). Nunca diminui. */
    public synchronized void extendTo(int ms) {
        int v = Math.min(capacityMs, ms);
        if (v > lengthMs) {
            lengthMs = v;
            dirty = true;
        }
    }

    /** Quadros em ordem de tempo, copiados para quem vai tocar em outra thread. */
    public synchronized Frame[] snapshot() {
        Frame[] out = frames.toArray(new Frame[0]);
        java.util.Arrays.sort(out, java.util.Comparator.comparingInt(Frame::timeMs));
        return out;
    }

    /** Cópia exata com outra identidade (copiadora e restauração pelo admin). */
    public synchronized Recording copy(UUID newId) {
        Recording r = new Recording(newId, capacityMs);
        r.lengthMs = lengthMs;
        r.bytes = bytes;
        r.speakers.addAll(speakers);
        r.frames.addAll(frames);
        r.sounds.addAll(sounds);
        r.dirty = true;
        return r;
    }

    public synchronized void write(DataOutputStream out) throws IOException {
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
        out.writeInt(capacityMs);
        out.writeInt(lengthMs);
        out.writeShort(speakers.size());
        for (UUID u : speakers) {
            out.writeLong(u.getMostSignificantBits());
            out.writeLong(u.getLeastSignificantBits());
        }
        out.writeInt(frames.size());
        for (Frame f : frames) {
            out.writeInt(f.timeMs());
            out.writeByte(f.speaker());
            out.writeByte(f.gain());
            out.writeShort(f.opus().length);
            out.write(f.opus());
        }
        // nomes repetem muito: cada um vai uma vez só
        List<String> names = new ArrayList<>(new java.util.LinkedHashSet<>(sounds.stream().map(Sound::id).toList()));
        java.util.Map<String, Integer> at = new java.util.HashMap<>();
        out.writeInt(names.size());
        for (String n : names) {
            at.put(n, at.size());
            out.writeUTF(n);
        }
        out.writeInt(sounds.size());
        for (Sound s : sounds) {
            out.writeInt(s.timeMs());
            out.writeInt(at.get(s.id()));
            out.writeFloat(s.volume());
            out.writeFloat(s.pitch());
        }
    }

    public static Recording read(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC) throw new IOException("not a recording");
        int version = in.readInt();
        if (version < 1 || version > VERSION) throw new IOException("unknown version " + version);
        UUID id = new UUID(in.readLong(), in.readLong());
        int cap = in.readInt();
        if (cap <= 0 || cap > CassetteTier.LARGE.capacityMs) throw new IOException("bad capacity");
        Recording r = new Recording(id, cap);
        r.lengthMs = Math.max(0, Math.min(cap, in.readInt()));
        int sp = in.readUnsignedShort();
        if (sp > MAX_SPEAKERS) throw new IOException("too many speakers");
        for (int i = 0; i < sp; i++) r.speakers.add(new UUID(in.readLong(), in.readLong()));
        int n = in.readInt();
        if (n < 0 || n > cap / 20 * MAX_SPEAKERS) throw new IOException("bad frame count");
        for (int i = 0; i < n; i++) {
            int t = in.readInt();
            int s = in.readUnsignedByte();
            int g = in.readUnsignedByte();
            int len = in.readUnsignedShort();
            if (len > 1024 || s >= sp) throw new IOException("bad frame");
            byte[] data = new byte[len];
            in.readFully(data);
            r.frames.add(new Frame(t, s, g, data));
            r.bytes += len;
            if (r.bytes > MAX_BYTES) throw new IOException("too large");
        }
        if (version >= 2) {
            int names = in.readInt();
            if (names < 0 || names > MAX_SOUNDS) throw new IOException("bad sound names");
            String[] name = new String[names];
            for (int i = 0; i < names; i++) name[i] = in.readUTF();
            int count = in.readInt();
            if (count < 0 || count > MAX_SOUNDS) throw new IOException("bad sound count");
            for (int i = 0; i < count; i++) {
                int t = in.readInt(), k = in.readInt();
                float vol = in.readFloat(), pitch = in.readFloat();
                if (k < 0 || k >= names) throw new IOException("bad sound");
                r.sounds.add(new Sound(t, name[k], vol, pitch));
            }
        }
        return r;
    }
}
