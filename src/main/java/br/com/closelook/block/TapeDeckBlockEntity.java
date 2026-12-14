package br.com.closelook.block;

import br.com.closelook.audio.*;
import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Copiadora de fitas: original de um lado, fita virgem do mesmo tipo do outro. A cópia toca o áudio inteiro do
 * original em tempo real (uma fita de 10 minutos leva 10 minutos) e, no fim, a fita de destino recebe uma cópia
 * exata. Tirar qualquer fita no meio cancela a cópia.
 */
public class TapeDeckBlockEntity extends BlockEntity {
    public static final int SOURCE = 0, TARGET = 1;
    private final SimpleContainer slots = new SimpleContainer(2) {
        @Override
        public void setChanged() {
            super.setChanged();
            TapeDeckBlockEntity.this.slotsChanged();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    };
    private boolean copying;
    private int totalMs;
    private long startNanos;
    @Nullable
    private UUID copySource;
    @Nullable
    private VoiceBridge.Playback playback;
    @Nullable
    private TapeSounds ambient;

    public TapeDeckBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TAPE_DECK.get(), pos, state);
    }

    public SimpleContainer slots() {
        return slots;
    }

    public boolean copying() {
        return copying;
    }

    public int totalMs() {
        return copying ? totalMs : Cassette.length(slots.getItem(SOURCE));
    }

    public int progressMs() {
        return copying ? Math.min(totalMs, (int) ((System.nanoTime() - startNanos) / 1_000_000L)) : 0;
    }

    private void slotsChanged() {
        setChanged();
        if (!copying) return;
        ItemStack src = slots.getItem(SOURCE), dst = slots.getItem(TARGET);
        if (src.isEmpty() || dst.isEmpty() || !java.util.Objects.equals(Cassette.recording(src), copySource)) cancel(null);
    }

    private void say(@Nullable ServerPlayer p, String key, Object... args) {
        if (p != null) p.displayClientMessage(Component.translatable(key, args), true);
    }

    /** Começa a cópia, conferindo as duas fitas. */
    public boolean start(@Nullable ServerPlayer p) {
        if (!(level instanceof ServerLevel server) || copying) return false;
        ItemStack src = slots.getItem(SOURCE), dst = slots.getItem(TARGET);
        if (src.isEmpty() || dst.isEmpty()) {
            say(p, "closelook.deck.need_both");
            return false;
        }
        if (Cassette.tier(src) != Cassette.tier(dst)) {
            say(p, "closelook.deck.same_tier");
            return false;
        }
        if (Cassette.blank(src)) {
            say(p, "closelook.recorder.empty_tape");
            return false;
        }
        if (!Cassette.blank(dst)) {
            // Nunca grava por cima: o destino precisa ser virgem.
            say(p, "closelook.deck.target_used");
            return false;
        }
        Recording rec = RecordingStore.get(server.getServer()).get(Cassette.recording(src));
        if (rec == null) {
            say(p, "closelook.recorder.missing_audio");
            return false;
        }
        copying = true;
        copySource = rec.id();
        totalMs = Cassette.length(src);
        startNanos = System.nanoTime();
        playback = VoiceBridge.play(server, worldPosition, rec, 0, totalMs, () -> {
        });
        ambient = new TapeSounds(server, worldPosition, rec, 0);
        level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.6f, 0.9f);
        setChanged();
        return true;
    }

    private void quiet() {
        if (playback != null) playback.stop();
        playback = null;
        if (ambient != null) ambient.stop();
        ambient = null;
    }

    public void cancel(@Nullable ServerPlayer p) {
        if (!copying) return;
        copying = false;
        copySource = null;
        quiet();
        if (level != null) level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.6f, 1.2f);
        say(p, "closelook.deck.cancelled");
        setChanged();
    }

    private void finish() {
        copying = false;
        quiet();
        if (!(level instanceof ServerLevel server)) return;
        ItemStack src = slots.getItem(SOURCE), dst = slots.getItem(TARGET);
        Recording copy = copySource == null ? null : RecordingStore.get(server.getServer()).copy(copySource);
        copySource = null;
        if (copy == null || src.isEmpty() || dst.isEmpty()) return;
        ItemStack out = dst.copy();
        var reg = br.com.closelook.core.EvidenceRegistry.get(server.getServer());
        var origin = reg.recording(Cassette.recording(src));
        reg.addRecording(copy.id(), Cassette.tier(src), origin == null ? null : origin.creator,
                origin == null ? "" : origin.creatorName, Cassette.recording(src));
        reg.updateRecording(copy.id(), Cassette.length(src), Cassette.label(src));
        Cassette.setRecording(out, copy.id());
        Cassette.setCopy(out, true);
        Cassette.setLength(out, Cassette.length(src));
        Cassette.setHead(out, 0);
        Cassette.setLabel(out, Cassette.label(src));
        slots.removeItemNoUpdate(TARGET);
        slots.setItem(TARGET, out);
        level.playSound(null, worldPosition, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.7f, 1.7f);
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TapeDeckBlockEntity be) {
        if (be.copying && be.ambient != null) be.ambient.tick(be.progressMs());
        if (be.copying && be.progressMs() >= be.totalMs) be.finish();
    }

    @Override
    public void setRemoved() {
        quiet();
        super.setRemoved();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag l = new ListTag();
        for (int i = 0; i < 2; i++) {
            ItemStack s = slots.getItem(i);
            if (s.isEmpty()) continue;
            CompoundTag t = s.save(new CompoundTag());
            t.putByte("Slot", (byte) i);
            l.add(t);
        }
        tag.put("Tapes", l);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ListTag l = tag.getList("Tapes", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag t = l.getCompound(i);
            int slot = t.getByte("Slot");
            if (slot >= 0 && slot < 2) slots.setItem(slot, ItemStack.of(t));
        }
        copying = false; // cópia interrompida pelo recarregamento: recomeça do zero
    }
}
