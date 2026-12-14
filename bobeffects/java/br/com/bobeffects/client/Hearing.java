package br.com.bobeffects.client;

import br.com.bobeffects.BobEffects;
import br.com.bobeffects.Disease;
import br.com.bobeffects.DiseaseEffect;
import br.com.bobeffects.Diseases;
import br.com.bobeffects.Symptom;
import com.mojang.blaze3d.audio.Channel;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.client.event.sound.PlayStreamingSourceEvent;
import net.minecraftforge.client.event.sound.SoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.EXTEfx;

import java.lang.reflect.Field;

/**
 * Como quem está doente ouve: abafado (tontura forte ou doença) ou metálico. São filtros do próprio OpenAL, postos em
 * cada som quando ele começa; os avisos chegam na linha de execução do som, que é a única que pode mexer nele.
 */
@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT)
public final class Hearing {
    private static volatile Disease.Sound mode = Disease.Sound.NORMAL;
    private static Field source;
    private static boolean broken;
    private static int muffled, quiet, effect, slot;

    private Hearing() {
    }

    public static Disease.Sound mode() {
        return mode;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var p = Minecraft.getInstance().player;
        Disease.Sound now = Disease.Sound.NORMAL;
        if (p != null && !p.getActiveEffects().isEmpty()) {
            if (Symptom.DIZZINESS.felt(p) > 0 || Symptom.FAINTNESS.felt(p) > 0.6f) now = Disease.Sound.MUFFLED;
            for (var i : p.getActiveEffects()) if (i.getEffect() instanceof DiseaseEffect x) {
                Disease d = Diseases.get(x.slot);
                if (d != null && d.sound() != Disease.Sound.NORMAL && now != Disease.Sound.ROBOT) now = d.sound();
            }
        }
        mode = now;
    }

    @SubscribeEvent
    public static void onSound(PlaySoundSourceEvent e) {
        apply(e);
    }

    @SubscribeEvent
    public static void onStream(PlayStreamingSourceEvent e) {
        apply(e);
    }

    private static void apply(SoundEvent.SoundSourceEvent e) {
        Disease.Sound m = mode;
        // o Sound Physics cuida dos mesmos filtros: dois mexendo neles dá chiado
        if (m == Disease.Sound.NORMAL || broken || ModList.get().isLoaded("sound_physics_remastered")) return;
        try {
            if (source == null) source = ObfuscationReflectionHelper.findField(Channel.class, "f_83642_");
            int id = source.getInt(e.getChannel());
            AL10.alGetError();
            // o dispositivo de som pode ter mudado: os objetos de antes não existem mais
            if (muffled == 0 || !EXTEfx.alIsFilter(muffled) || !EXTEfx.alIsAuxiliaryEffectSlot(slot)) create();
            if (m == Disease.Sound.MUFFLED) AL10.alSourcei(id, EXTEfx.AL_DIRECT_FILTER, muffled);
            else {
                AL10.alSourcei(id, EXTEfx.AL_DIRECT_FILTER, quiet);
                AL11.alSource3i(id, EXTEfx.AL_AUXILIARY_SEND_FILTER, slot, 0, EXTEfx.AL_FILTER_NULL);
            }
            int error = AL10.alGetError();
            if (error != 0) throw new IllegalStateException("OpenAL " + error);
        } catch (Throwable t) {
            broken = true;
            LogUtils.getLogger().warn("Bob Effects: esta placa de som não aceita filtros; o som fica normal", t);
        }
    }

    private static void create() {
        muffled = filter(0.85f, 0.035f);
        quiet = filter(0.22f, 0.6f);
        effect = EXTEfx.alGenEffects();
        EXTEfx.alEffecti(effect, EXTEfx.AL_EFFECT_TYPE, EXTEfx.AL_EFFECT_RING_MODULATOR);
        EXTEfx.alEffectf(effect, EXTEfx.AL_RING_MODULATOR_FREQUENCY, 620);
        EXTEfx.alEffectf(effect, EXTEfx.AL_RING_MODULATOR_HIGHPASS_CUTOFF, 500);
        EXTEfx.alEffecti(effect, EXTEfx.AL_RING_MODULATOR_WAVEFORM, EXTEfx.AL_RING_MODULATOR_SQUARE);
        slot = EXTEfx.alGenAuxiliaryEffectSlots();
        EXTEfx.alAuxiliaryEffectSloti(slot, EXTEfx.AL_EFFECTSLOT_EFFECT, effect);
        EXTEfx.alAuxiliaryEffectSlotf(slot, EXTEfx.AL_EFFECTSLOT_GAIN, 0.8f);
    }

    private static int filter(float gain, float high) {
        int f = EXTEfx.alGenFilters();
        EXTEfx.alFilteri(f, EXTEfx.AL_FILTER_TYPE, EXTEfx.AL_FILTER_LOWPASS);
        EXTEfx.alFilterf(f, EXTEfx.AL_LOWPASS_GAIN, gain);
        EXTEfx.alFilterf(f, EXTEfx.AL_LOWPASS_GAINHF, high);
        return f;
    }
}
