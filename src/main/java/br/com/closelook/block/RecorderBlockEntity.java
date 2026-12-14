package br.com.closelook.block;

import br.com.closelook.audio.*;
import br.com.closelook.item.PortableRecorderItem;
import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Gravador colocado. Grava a voz de quem está perto (via Simple Voice Chat) e os sons em volta, sempre a partir do fim do áudio já
 * existente (nunca grava por cima), toca a fita na posição do bloco, para no fim da fita com o som de fim de fita.
 * Tocar com a cabeça no fim repete os últimos 5 segundos; para voltar ao começo é preciso rebobinar.
 */
public class RecorderBlockEntity extends BlockEntity {
    public static final int REPLAY_TAIL_MS = 5000;
    private ItemStack tape = ItemStack.EMPTY;
    private int color = PortableRecorderItem.DEFAULT_COLOR;
    private int lastPower;

    // estado de execução (não salvo: ao recarregar o mundo o gravador volta parado)
    @Nullable
    private RecorderSessions.Session session;
    @Nullable
    private Recording recording;
    @Nullable
    private VoiceBridge.Playback playback;
    @Nullable
    private TapeSounds ambient;
    private long playStartNanos;
    private int playFrom, playTo;
    private int ticks;
    /** Rebobinando: a cabeça volta {@link br.com.closelook.audio.Cassette#REWIND_MS_PER_TICK} por tick até o começo. */
    private boolean rewinding;

    public RecorderBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RECORDER.get(), pos, state);
    }

    public ItemStack tape() {
        return tape;
    }

    public int color() {
        return color;
    }

    public void setColor(int c) {
        color = c;
        setChanged();
        sync();
    }

    public RecorderMode mode() {
        BlockState s = getBlockState();
        return s.hasProperty(RecorderBlock.MODE) ? s.getValue(RecorderBlock.MODE) : RecorderMode.IDLE;
    }

    private void setMode(RecorderMode m) {
        if (level == null) return;
        BlockState s = getBlockState();
        if (s.hasProperty(RecorderBlock.MODE) && s.getValue(RecorderBlock.MODE) != m)
            level.setBlock(worldPosition, s.setValue(RecorderBlock.MODE, m), 3);
    }

    private void setHasTape() {
        if (level == null) return;
        BlockState s = getBlockState();
        boolean has = !tape.isEmpty();
        if (s.hasProperty(RecorderBlock.HAS_TAPE) && s.getValue(RecorderBlock.HAS_TAPE) != has)
            level.setBlock(worldPosition, s.setValue(RecorderBlock.HAS_TAPE, has), 3);
    }

    /** Posição atual da cabeça (com a fita rodando, calculada pelo relógio). */
    public int headMs() {
        if (tape.isEmpty()) return 0;
        if (mode() == RecorderMode.RECORDING && session != null)
            return Math.min(session.capacityMs, session.nowMs(System.nanoTime()));
        if (mode() == RecorderMode.PLAYING) return Math.min(playTo, playFrom + (int) ((System.nanoTime() - playStartNanos) / 1_000_000L));
        return Cassette.head(tape);
    }

    public int lengthMs() {
        return tape.isEmpty() ? 0 : Cassette.length(tape);
    }

    public int capacityMs() {
        CassetteTier t = Cassette.tier(tape);
        return t == null ? 0 : t.capacityMs;
    }

    // ---------------------------------------------------------------- fita

    public boolean insert(ItemStack stack) {
        if (!tape.isEmpty() || !Cassette.is(stack)) return false;
        tape = stack.split(1);
        changed();
        click(1.2f);
        return true;
    }

    /** Retira a fita (parando o que estiver rodando). */
    public ItemStack eject() {
        stop(null);
        ItemStack out = tape;
        tape = ItemStack.EMPTY;
        changed();
        return out;
    }

    /** Usado pela tela (slot): troca direta, sempre com o gravador parado. */
    public void setTapeDirect(ItemStack stack) {
        stop(null);
        tape = stack;
        changed();
    }

    private void changed() {
        setChanged();
        setHasTape();
        sync();
    }

    private void sync() {
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---------------------------------------------------------------- comandos

    private void say(@Nullable ServerPlayer p, String key, Object... args) {
        if (p != null) p.displayClientMessage(Component.translatable(key, args), true);
    }

    private void click(float pitch) {
        if (level != null) level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5f, pitch);
    }

    private void tapeEnd() {
        if (level == null) return;
        level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.7f, 1.7f);
        level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.7f, 0.6f);
    }

    /** Começa a gravar no fim do que já existe na fita. */
    public boolean record(@Nullable ServerPlayer p) {
        if (!(level instanceof ServerLevel server)) return false;
        if (tape.isEmpty()) {
            say(p, "closelook.recorder.no_tape");
            return false;
        }
        if (mode() == RecorderMode.RECORDING) return true;
        rewinding = false;
        if (mode() == RecorderMode.PLAYING) stop(null);
        CassetteTier tier = Cassette.tier(tape);
        RecordingStore store = RecordingStore.get(server.getServer());
        Recording rec = store.get(Cassette.recording(tape));
        if (rec == null) {
            if (!Cassette.blank(tape)) {
                // A fita aponta para um áudio que sumiu do disco: não grava por cima de nada, avisa.
                say(p, "closelook.recorder.missing_audio");
                return false;
            }
            rec = store.create(tier);
            Cassette.setRecording(tape, rec.id());
            br.com.closelook.core.EvidenceRegistry.get(server.getServer()).addRecording(rec.id(), tier,
                    p == null ? null : p.getUUID(), p == null ? "redstone" : p.getGameProfile().getName(), null);
        }
        int start = Math.max(Cassette.length(tape), rec.lengthMs());
        if (start >= rec.capacityMs()) {
            say(p, "closelook.recorder.tape_full");
            tapeEnd();
            return false;
        }
        recording = rec;
        session = RecorderSessions.start(server.dimension(), worldPosition, start, rec.capacityMs());
        Cassette.setHead(tape, start);
        setMode(RecorderMode.RECORDING);
        click(0.8f);
        if (!VoiceBridge.available()) say(p, "closelook.recorder.no_voicechat");
        setChanged();
        return true;
    }

    public boolean play(@Nullable ServerPlayer p) {
        if (!(level instanceof ServerLevel server)) return false;
        if (tape.isEmpty()) {
            say(p, "closelook.recorder.no_tape");
            return false;
        }
        if (mode() == RecorderMode.PLAYING) return true;
        rewinding = false;
        if (mode() == RecorderMode.RECORDING) stop(null);
        int len = Cassette.length(tape);
        if (len <= 0) {
            say(p, "closelook.recorder.empty_tape");
            return false;
        }
        int head = Cassette.head(tape);
        playFrom = head >= len ? Math.max(0, len - REPLAY_TAIL_MS) : head;
        playTo = len;
        playStartNanos = System.nanoTime();
        Recording rec = RecordingStore.get(server.getServer()).get(Cassette.recording(tape));
        if (rec != null) playback = VoiceBridge.play(server, worldPosition, rec, playFrom, playTo, () -> {
        });
        else say(p, "closelook.recorder.missing_audio");
        ambient = rec == null ? null : new TapeSounds(server, worldPosition, rec, playFrom);
        setMode(RecorderMode.PLAYING);
        click(1.0f);
        return true;
    }

    /** Para gravação ou reprodução; a cabeça fica onde parou. */
    public void stop(@Nullable ServerPlayer p) {
        if (rewinding) {
            rewinding = false;
            setChanged();
            click(1.4f);
            return;
        }
        RecorderMode m = mode();
        if (m == RecorderMode.RECORDING) finishRecording(false);
        else if (m == RecorderMode.PLAYING) finishPlaying(false);
        else if (p != null) click(1.4f);
    }

    public void rewind(@Nullable ServerPlayer p) {
        if (tape.isEmpty()) {
            say(p, "closelook.recorder.no_tape");
            return;
        }
        if (rewinding) return;
        stop(null);
        if (Cassette.head(tape) <= 0) {
            click(1.4f);
            return;
        }
        // Leva alguns segundos (proporcional ao quanto a fita andou), com o chiado do rebobinar.
        rewinding = true;
        click(0.9f);
    }

    public boolean rewinding() {
        return rewinding;
    }

    private void rewindTick() {
        if (tape.isEmpty()) {
            rewinding = false;
            return;
        }
        int head = Math.max(0, Cassette.head(tape) - Cassette.REWIND_MS_PER_TICK);
        Cassette.setHead(tape, head);
        if (level != null && ticks % 6 == 0)
            level.playSound(null, worldPosition, br.com.closelook.audio.Cassette.rewindSound(), SoundSource.BLOCKS, 0.45f, 1.9f);
        if (head == 0) {
            rewinding = false;
            if (level != null) level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.8f, 0.7f);
        }
        setChanged();
    }

    /** Controle remoto: começa a gravar e só quem apertou ouve o aviso. */
    public boolean remoteRecord(ServerPlayer p) {
        boolean ok = record(p);
        if (ok) p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.6f, 1.8f);
        else p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.6f, 0.6f);
        return ok;
    }

    /** Redstone: nível 3 rebobina, 2 toca, 15 começa a gravar, 14 para a gravação. Age na mudança de nível. */
    public void redstone(int power) {
        if (power == lastPower) return;
        lastPower = power;
        setChanged();
        switch (power) {
            case 3 -> rewind(null);
            case 2 -> play(null);
            case 15 -> record(null);
            case 14 -> {
                if (mode() == RecorderMode.RECORDING) stop(null);
            }
            default -> {
            }
        }
    }

    public void setLabel(String label) {
        if (tape.isEmpty()) return;
        Cassette.setLabel(tape, label);
        setChanged();
        if (level instanceof ServerLevel server && Cassette.recording(tape) != null)
            br.com.closelook.core.EvidenceRegistry.get(server.getServer()).updateRecording(Cassette.recording(tape), Cassette.length(tape),
                    Cassette.label(tape));
    }

    // ---------------------------------------------------------------- tick

    private void drain() {
        if (session == null || recording == null) return;
        RecorderSessions.Captured c;
        int n = 0;
        while ((c = session.queue.poll()) != null && n++ < 2000)
            recording.append(c.timeMs(), c.speaker(), c.gain(), c.opus(), session.startMs);
        Recording.Sound s;
        while ((s = session.sounds.poll()) != null) recording.appendSound(s.timeMs(), s.id(), s.volume(), s.pitch(), session.startMs);
    }

    private void finishRecording(boolean reachedEnd) {
        RecorderSessions.Session s = session;
        Recording rec = recording;
        if (level != null) RecorderSessions.stop(level.dimension(), worldPosition);
        if (s != null && rec != null) {
            drain();
            int now = Math.min(s.capacityMs, s.nowMs(System.nanoTime()));
            rec.extendTo(now);
            Cassette.setLength(tape, rec.lengthMs());
            Cassette.setHead(tape, rec.lengthMs());
            // Grava já no disco: uma queda do servidor não perde o que foi gravado.
            if (level instanceof ServerLevel server) {
                RecordingStore.get(server.getServer()).save(rec);
                br.com.closelook.core.EvidenceRegistry.get(server.getServer()).updateRecording(rec.id(), rec.lengthMs(), Cassette.label(tape));
            }
        }
        session = null;
        recording = null;
        setMode(RecorderMode.IDLE);
        setChanged();
        if (reachedEnd) tapeEnd();
        else click(1.4f);
    }

    private void finishPlaying(boolean reachedEnd) {
        int head = reachedEnd ? playTo : headMs();
        if (playback != null) playback.stop();
        playback = null;
        if (ambient != null) ambient.stop();
        ambient = null;
        if (!tape.isEmpty()) Cassette.setHead(tape, head);
        setMode(RecorderMode.IDLE);
        setChanged();
        if (reachedEnd) tapeEnd();
        else click(1.4f);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RecorderBlockEntity be) {
        be.ticks++;
        if (be.rewinding) {
            be.rewindTick();
            return;
        }
        RecorderMode m = be.mode();
        if (m == RecorderMode.RECORDING) {
            if (be.session == null || be.tape.isEmpty()) {
                be.session = null;
                be.setMode(RecorderMode.IDLE);
                return;
            }
            be.drain();
            int now = Math.min(be.session.capacityMs, be.session.nowMs(System.nanoTime()));
            if (be.recording != null) be.recording.extendTo(now);
            if (be.ticks % 20 == 0) {
                Cassette.setLength(be.tape, now);
                Cassette.setHead(be.tape, now);
                be.setChanged();
            }
            if (now >= be.session.capacityMs) be.finishRecording(true);
        } else if (m == RecorderMode.PLAYING) {
            if (be.tape.isEmpty() || be.playTo <= 0) {
                be.setMode(RecorderMode.IDLE);
                return;
            }
            if (be.ambient != null) be.ambient.tick(be.headMs());
            if (be.headMs() >= be.playTo) be.finishPlaying(true);
        }
    }

    @Override
    public void setRemoved() {
        // Bloco removido/descarregado: encerra sessão e reprodução (sem vazar canal de áudio nem fila de voz).
        if (session != null && level != null) {
            RecorderSessions.stop(level.dimension(), worldPosition);
            if (recording != null && level instanceof ServerLevel server) {
                drain();
                recording.extendTo(Math.min(session.capacityMs, session.nowMs(System.nanoTime())));
                if (!tape.isEmpty()) {
                    Cassette.setLength(tape, recording.lengthMs());
                    Cassette.setHead(tape, recording.lengthMs());
                }
                RecordingStore.get(server.getServer()).save(recording);
            }
        }
        if (playback != null) playback.stop();
        if (ambient != null) ambient.stop();
        ambient = null;
        session = null;
        recording = null;
        playback = null;
        super.setRemoved();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Sem sessão em memória (mundo recarregado): volta a parado.
        if (level != null && !level.isClientSide && mode() != RecorderMode.IDLE && session == null && playback == null) {
            BlockState s = getBlockState();
            level.setBlock(worldPosition, s.setValue(RecorderBlock.MODE, RecorderMode.IDLE), 3);
        }
    }

    // ---------------------------------------------------------------- NBT

    public CompoundTag saveContents(CompoundTag tag) {
        if (!tape.isEmpty()) tag.put("Tape", tape.save(new CompoundTag()));
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        saveContents(tag);
        tag.putInt("Color", color);
        tag.putByte("Power", (byte) lastPower);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        tape = tag.contains("Tape") ? ItemStack.of(tag.getCompound("Tape")) : ItemStack.EMPTY;
        if (tag.contains("Color")) color = tag.getInt("Color");
        lastPower = tag.getByte("Power");
        if (level != null && level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        t.putInt("Color", color);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
