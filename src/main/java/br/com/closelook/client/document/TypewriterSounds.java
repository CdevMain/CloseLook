package br.com.closelook.client.document;

import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Sons da máquina de escrever, tocados só para quem deixou ligado (opção do cliente). */
public final class TypewriterSounds {
    private static final RandomSource RND = RandomSource.create();

    private TypewriterSounds() {
    }

    public static boolean enabled() {
        return CloseLookConfig.CLIENT.typewriterSound.get();
    }

    public static void toggle() {
        CloseLookConfig.CLIENT.typewriterSound.set(!enabled());
        CloseLookConfig.CLIENT.typewriterSound.save();
    }

    private static void ui(SoundEvent e, float pitch, float volume) {
        if (!enabled()) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume * CloseLookConfig.soundVolume()));
    }

    /** Uma tecla: clec. */
    public static void key() {
        ui(ModSounds.TYPEWRITER_KEY.get(), 0.9f + RND.nextFloat() * 0.2f, 0.7f);
    }

    /** Nova linha: o carro volta e o sininho toca. */
    public static void newLine() {
        ui(ModSounds.TYPEWRITER_CARRIAGE.get(), 1f, 0.6f);
        ui(ModSounds.TYPEWRITER_BELL.get(), 1f, 0.5f);
    }

    /** A folha sai do rolo. */
    public static void sheetOut(BlockPos pos) {
        if (!enabled()) return;
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        float v = (float) CloseLookConfig.soundVolume();
        level.playLocalSound(pos, ModSounds.TYPEWRITER_CARRIAGE.get(), SoundSource.BLOCKS, 0.7f * v, 1.1f, false);
        level.playLocalSound(pos, ModSounds.TYPEWRITER_BELL.get(), SoundSource.BLOCKS, 0.6f * v, 1f, false);
    }
}
