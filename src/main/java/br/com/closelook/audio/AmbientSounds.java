package br.com.closelook.audio;

import br.com.closelook.CloseLook;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * O que se ouve em volta de um gravador: todo som que o servidor manda tocar (blocos, passos, portas, bichos, blocos
 * musicais, outros mods) e os que o jogo toca por outro caminho (blocos quebrados, explosões, trovões, toca-discos).
 * Sem gravador gravando, não faz nada.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AmbientSounds {
    private AmbientSounds() {
    }

    private static void hear(Level level, Vec3 at, Holder<SoundEvent> sound, float volume, float pitch) {
        if (sound != null) hear(level, at, sound.value(), volume, pitch);
    }

    private static void hear(Level level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        if (RecorderSessions.active() == 0 || !(level instanceof ServerLevel) || volume <= 0) return;
        RecorderSessions.sound(level.dimension(), at, sound.getLocation().toString(), Math.min(1, volume), pitch, sound.getRange(volume));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSound(PlayLevelSoundEvent.AtPosition e) {
        hear(e.getLevel(), e.getPosition(), e.getSound(), e.getNewVolume(), e.getNewPitch());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onEntitySound(PlayLevelSoundEvent.AtEntity e) {
        hear(e.getLevel(), e.getEntity().position(), e.getSound(), e.getNewVolume(), e.getNewPitch());
    }

    @SubscribeEvent
    public static void onGameEvent(VanillaGameEvent e) {
        if (RecorderSessions.active() == 0 || !(e.getLevel() instanceof ServerLevel level)) return;
        GameEvent g = e.getVanillaEvent();
        if (g == GameEvent.BLOCK_DESTROY) {
            BlockState s = e.getContext().affectedState();
            if (s == null || s.isAir()) return;
            var type = s.getSoundType();
            hear(level, e.getEventPosition(), type.getBreakSound(), (type.getVolume() + 1) / 2, type.getPitch() * 0.8f);
        } else if (g == GameEvent.JUKEBOX_PLAY || g == GameEvent.JUKEBOX_STOP_PLAY) {
            // o toca-discos avisa a cada segundo: cada gravador guarda só o começo e o fim da música
            var pos = net.minecraft.core.BlockPos.containing(e.getEventPosition());
            String song = "";
            if (g == GameEvent.JUKEBOX_PLAY && level.getBlockEntity(pos) instanceof JukeboxBlockEntity j
                    && j.getFirstItem().getItem() instanceof RecordItem r) song = r.getSound().getLocation().toString();
            RecorderSessions.music(level.dimension(), pos, song);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        hear(e.getLevel(), e.getExplosion().getPosition(), SoundEvents.GENERIC_EXPLODE, 4, 0.7f);
    }

    @SubscribeEvent
    public static void onThunder(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof LightningBolt b) hear(e.getLevel(), b.position(), SoundEvents.LIGHTNING_BOLT_THUNDER, 10000, 0.9f);
    }
}
