package br.com.closelook.client.audio;

import br.com.closelook.network.packets.S2CTapeSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Toca no cliente os sons do ambiente de uma fita e os para junto com ela (sem calar sons iguais do mundo). */
public final class TapeSoundPlayer {
    private static final Map<Object, List<SoundInstance>> PLAYING = new HashMap<>();

    private TapeSoundPlayer() {
    }

    public static void receive(S2CTapeSound m) {
        Minecraft mc = Minecraft.getInstance();
        var sounds = mc.getSoundManager();
        // o que já terminou sai da lista
        PLAYING.values().removeIf(l -> {
            l.removeIf(s -> !sounds.isActive(s));
            return l.isEmpty();
        });
        Object key = m.holder() >= 0 ? (Object) m.holder() : m.pos();
        ResourceLocation id = m.sound().isEmpty() ? null : ResourceLocation.tryParse(m.sound());
        if (m.volume() <= 0) {
            List<SoundInstance> l = PLAYING.get(key);
            if (l != null) l.removeIf(s -> {
                if (id != null && !id.equals(s.getLocation())) return false;
                sounds.stop(s);
                return true;
            });
            return;
        }
        // som de um mod que este jogador não tem: fica em silêncio
        if (id == null || mc.level == null || sounds.getSoundEvent(id) == null) return;
        var holder = m.holder() < 0 ? null : mc.level.getEntity(m.holder());
        // levado por alguém: o som acompanha a pessoa
        SoundInstance s = holder != null ? new net.minecraft.client.resources.sounds.EntityBoundSoundInstance(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id),
                SoundSource.RECORDS, Math.min(1, m.volume()), Math.max(0.5f, Math.min(2, m.pitch())), holder, mc.level.random.nextLong()) : new SimpleSoundInstance(id, SoundSource.RECORDS, Math.min(1, m.volume()), Math.max(0.5f, Math.min(2, m.pitch())),
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.LINEAR,
                m.pos().getX() + 0.5, m.pos().getY() + 0.5, m.pos().getZ() + 0.5, false);
        sounds.play(s);
        PLAYING.computeIfAbsent(key, k -> new ArrayList<>()).add(s);
    }

    public static void clear() {
        PLAYING.clear();
    }
}
