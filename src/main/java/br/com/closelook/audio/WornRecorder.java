package br.com.closelook.audio;

import br.com.closelook.CloseLook;
import br.com.closelook.block.RecorderBlock;
import br.com.closelook.block.RecorderBlockEntity;
import br.com.closelook.block.RecorderMode;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.core.EvidenceRegistry;
import br.com.closelook.item.PortableRecorderItem;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CRecorderHud;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gravador levado por alguém: no slot do Curios, na mão ou na mochila. Grava e toca a partir de onde a pessoa está, e
 * acompanha os passos dela. Cada pessoa tem um aparelho rodando por vez; tirou a fita, largou o gravador ou saiu do
 * jogo, ele para e guarda o que gravou.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID)
public final class WornRecorder {
    private static final Map<UUID, WornRecorder> RUNNING = new ConcurrentHashMap<>();

    private final ServerPlayer player;
    private final ServerLevel level;
    private final UUID tapeId;
    private ItemStack device;
    private RecorderMode mode = RecorderMode.IDLE;
    private boolean rewinding;
    @Nullable
    private Recording recording;
    @Nullable
    private RecorderSessions.Session session;
    @Nullable
    private VoiceBridge.Playback playback;
    @Nullable
    private TapeSounds ambient;
    private long playStart;
    private int playFrom, playTo, ticks;

    private WornRecorder(ServerPlayer player, ItemStack device, UUID tapeId) {
        this.player = player;
        this.level = player.serverLevel();
        this.device = device;
        this.tapeId = tapeId;
    }

    // ---------------------------------------------------------------- qual aparelho

    private static List<ItemStack> carried(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        if (CompatRegistry.curios() != null) for (ItemStack s : CompatRegistry.curios().equipped(p)) if (s.getItem() instanceof PortableRecorderItem) out.add(s);
        for (ItemStack s : List.of(p.getMainHandItem(), p.getOffhandItem())) if (s.getItem() instanceof PortableRecorderItem) out.add(s);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof PortableRecorderItem) out.add(s);
        }
        return out;
    }

    /** O que a tecla comanda: o que está rodando; senão o do slot, o da mão ou o da mochila, nessa ordem. */
    public static ItemStack of(ServerPlayer p) {
        WornRecorder w = RUNNING.get(p.getUUID());
        if (w != null && w.find()) return w.device;
        List<ItemStack> all = carried(p);
        return all.isEmpty() ? ItemStack.EMPTY : all.get(0);
    }

    /** O aparelho ainda está com a pessoa, com a mesma fita? */
    private boolean find() {
        ItemStack other = null;
        for (ItemStack s : carried(player)) {
            if (!tapeId.equals(Cassette.recording(PortableRecorderItem.tape(s)))) continue;
            if (s == device) return true;
            if (other == null) other = s;
        }
        if (other != null) device = other;
        return other != null;
    }

    @Nullable
    private static WornRecorder running(ServerPlayer p, ItemStack recorder) {
        WornRecorder w = RUNNING.get(p.getUUID());
        return w != null && w.find() && w.device == recorder ? w : null;
    }

    // ---------------------------------------------------------------- para a tela

    /** 0 parado, 1 gravando, 2 tocando, 3 rebobinando. */
    public static int state(ServerPlayer p, ItemStack recorder) {
        WornRecorder w = running(p, recorder);
        return w == null ? 0 : w.rewinding ? 3 : w.mode.ordinal();
    }

    public static int head(ServerPlayer p, ItemStack recorder) {
        WornRecorder w = running(p, recorder);
        return w == null ? Cassette.head(PortableRecorderItem.tape(recorder)) : w.headMs();
    }

    private int headMs() {
        if (mode == RecorderMode.RECORDING && session != null) return Math.min(session.capacityMs, session.nowMs(System.nanoTime()));
        if (mode == RecorderMode.PLAYING) return Math.min(playTo, playFrom + (int) ((System.nanoTime() - playStart) / 1_000_000L));
        return Cassette.head(PortableRecorderItem.tape(device));
    }

    // ---------------------------------------------------------------- comandos

    public static void press(ServerPlayer p, ItemStack recorder, RecorderBlock.Button b) {
        if (!(recorder.getItem() instanceof PortableRecorderItem)) {
            say(p, "closelook.recorder.none");
            return;
        }
        ItemStack tape = PortableRecorderItem.tape(recorder);
        if (tape.isEmpty()) {
            say(p, "closelook.recorder.no_tape");
            return;
        }
        WornRecorder now = running(p, recorder);
        if (b == RecorderBlock.Button.STOP) {
            if (now != null) now.end(false);
            else click(p, 1.4f);
            return;
        }
        if (now != null && (b == RecorderBlock.Button.RECORD && now.mode == RecorderMode.RECORDING || b == RecorderBlock.Button.PLAY && now.mode == RecorderMode.PLAYING
                || b == RecorderBlock.Button.REWIND && now.rewinding)) return;
        stop(p);
        tape = PortableRecorderItem.tape(recorder);
        switch (b) {
            case RECORD -> record(p, recorder, tape);
            case PLAY -> play(p, recorder, tape);
            default -> rewind(p, recorder, tape);
        }
    }

    /** A tecla de gravar: começa, ou para o que estiver rodando. */
    public static void toggle(ServerPlayer p) {
        press(p, of(p), RUNNING.containsKey(p.getUUID()) ? RecorderBlock.Button.STOP : RecorderBlock.Button.RECORD);
    }

    /** Para e guarda, se houver algo rodando com esta pessoa. */
    public static void stop(ServerPlayer p) {
        WornRecorder w = RUNNING.get(p.getUUID());
        if (w != null) w.end(false);
    }

    private static void record(ServerPlayer p, ItemStack recorder, ItemStack tape) {
        CassetteTier tier = Cassette.tier(tape);
        RecordingStore store = RecordingStore.get(p.server);
        Recording rec = store.get(Cassette.recording(tape));
        if (rec == null) {
            if (!Cassette.blank(tape)) {
                say(p, "closelook.recorder.missing_audio");
                return;
            }
            rec = store.create(tier);
            Cassette.setRecording(tape, rec.id());
            EvidenceRegistry.get(p.server).addRecording(rec.id(), tier, p.getUUID(), p.getGameProfile().getName(), null);
        }
        int start = Math.max(Cassette.length(tape), rec.lengthMs());
        if (start >= rec.capacityMs()) {
            say(p, "closelook.recorder.tape_full");
            tapeEnd(p);
            return;
        }
        Cassette.setHead(tape, start);
        PortableRecorderItem.setTape(recorder, tape);
        WornRecorder w = new WornRecorder(p, recorder, rec.id());
        w.recording = rec;
        w.session = RecorderSessions.start(p.getUUID(), p.level().dimension(), chest(p), start, rec.capacityMs());
        w.mode = RecorderMode.RECORDING;
        RUNNING.put(p.getUUID(), w);
        click(p, 0.8f);
        sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.9f);
        if (!VoiceBridge.available()) say(p, "closelook.recorder.no_voicechat");
        w.hud();
    }

    private static void play(ServerPlayer p, ItemStack recorder, ItemStack tape) {
        int len = Cassette.length(tape), head = Cassette.head(tape);
        UUID id = Cassette.recording(tape);
        if (len <= 0 || id == null) {
            say(p, "closelook.recorder.empty_tape");
            return;
        }
        Recording rec = RecordingStore.get(p.server).get(id);
        if (rec == null) {
            say(p, "closelook.recorder.missing_audio");
            return;
        }
        WornRecorder w = new WornRecorder(p, recorder, id);
        w.playFrom = head >= len ? Math.max(0, len - RecorderBlockEntity.REPLAY_TAIL_MS) : head;
        w.playTo = len;
        w.playStart = System.nanoTime();
        w.playback = VoiceBridge.play(w.level, chest(p), rec, w.playFrom, len, () -> {
        });
        w.ambient = new TapeSounds(w.level, p, rec, w.playFrom);
        w.mode = RecorderMode.PLAYING;
        RUNNING.put(p.getUUID(), w);
        click(p, 1);
        w.hud();
    }

    private static void rewind(ServerPlayer p, ItemStack recorder, ItemStack tape) {
        click(p, 0.9f);
        if (Cassette.head(tape) <= 0 || Cassette.recording(tape) == null) return;
        WornRecorder w = new WornRecorder(p, recorder, Cassette.recording(tape));
        w.rewinding = true;
        RUNNING.put(p.getUUID(), w);
        w.hud();
    }

    // ---------------------------------------------------------------- andando

    private static Vec3 chest(ServerPlayer p) {
        return p.position().add(0, p.getBbHeight() * 0.65, 0);
    }

    private static void say(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key), true);
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        Vec3 at = chest(p);
        // exatamente no aparelho: os cliques dele não entram na própria fita
        p.level().playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, volume, pitch);
    }

    private static void click(ServerPlayer p, float pitch) {
        sound(p, SoundEvents.STONE_BUTTON_CLICK_ON, 0.5f, pitch);
    }

    /** Fim da fita: o estalo da tecla subindo e dois toques. */
    private static void tapeEnd(ServerPlayer p) {
        sound(p, SoundEvents.DISPENSER_FAIL, 0.7f, 1.7f);
        sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f, 1);
        sound(p, SoundEvents.NOTE_BLOCK_BELL.value(), 0.6f, 1.5f);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p) tick(p);
    }

    public static void tick(ServerPlayer p) {
        WornRecorder w = RUNNING.get(p.getUUID());
        if (w != null) w.tick();
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) stop(p);
    }

    private void tick() {
        ticks++;
        // morreu, mudou de mundo, largou o aparelho ou tirou a fita
        if (!player.isAlive() || player.level() != level || !find()) {
            end(false);
            return;
        }
        if (rewinding) {
            rewindTick();
            return;
        }
        Vec3 at = chest(player);
        if (mode == RecorderMode.RECORDING && session != null && recording != null) {
            session.center = at;
            drain();
            int now = Math.min(session.capacityMs, session.nowMs(System.nanoTime()));
            recording.extendTo(now);
            if (ticks % 20 == 0) {
                write(now, now);
                hud();
            }
            if (now >= session.capacityMs) end(true);
        } else if (mode == RecorderMode.PLAYING) {
            int head = headMs();
            if (playback != null) playback.move(at);
            if (ambient != null) ambient.tick(head);
            if (ticks % 20 == 0) hud();
            if (head >= playTo) end(true);
        }
    }

    private void rewindTick() {
        ItemStack tape = PortableRecorderItem.tape(device);
        int head = Math.max(0, Cassette.head(tape) - Cassette.REWIND_MS_PER_TICK);
        write(Cassette.length(tape), head);
        if (ticks % 6 == 0) sound(player, Cassette.rewindSound(), 0.35f, 1.9f);
        if (ticks % 5 == 0) hud();
        if (head == 0) end(false);
    }

    private void write(int length, int head) {
        ItemStack tape = PortableRecorderItem.tape(device);
        if (tape.isEmpty()) return;
        Cassette.setLength(tape, length);
        Cassette.setHead(tape, head);
        PortableRecorderItem.setTape(device, tape);
    }

    private void drain() {
        if (session == null || recording == null) return;
        RecorderSessions.Captured c;
        int n = 0;
        while ((c = session.queue.poll()) != null && n++ < 2000) recording.append(c.timeMs(), c.speaker(), c.gain(), c.opus(), session.startMs);
        Recording.Sound s;
        while ((s = session.sounds.poll()) != null) recording.appendSound(s.timeMs(), s.id(), s.volume(), s.pitch(), session.startMs);
    }

    private void end(boolean reachedEnd) {
        if (!RUNNING.remove(player.getUUID(), this)) return;
        boolean here = find();
        int head = reachedEnd && mode == RecorderMode.PLAYING ? playTo : headMs();
        if (mode == RecorderMode.RECORDING && session != null && recording != null) {
            RecorderSessions.stop(player.getUUID());
            drain();
            recording.extendTo(Math.min(session.capacityMs, session.nowMs(System.nanoTime())));
            if (here) write(recording.lengthMs(), recording.lengthMs());
            RecordingStore.get(player.server).save(recording);
            EvidenceRegistry.get(player.server).updateRecording(recording.id(), recording.lengthMs(), here ? Cassette.label(PortableRecorderItem.tape(device)) : "");
        } else if (mode == RecorderMode.PLAYING) {
            if (playback != null) playback.stop();
            if (ambient != null) ambient.stop();
            if (here) write(Cassette.length(PortableRecorderItem.tape(device)), head);
        }
        mode = RecorderMode.IDLE;
        rewinding = false;
        if (reachedEnd) tapeEnd(player);
        else click(player, 1.4f);
        if (player.connection != null) NetworkHandler.sendTo(player, new S2CRecorderHud(0, 0, 0));
    }

    private void hud() {
        if (player.connection == null) return;
        int total = mode == RecorderMode.RECORDING && session != null ? session.capacityMs : mode == RecorderMode.PLAYING ? playTo : 0;
        NetworkHandler.sendTo(player, new S2CRecorderHud(rewinding ? 3 : mode.ordinal(), headMs(), total));
    }
}
