package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Sons próprios do mod (máquina de escrever). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, CloseLook.MODID);

    public static final RegistryObject<SoundEvent> TYPEWRITER_KEY = register("typewriter.key");
    public static final RegistryObject<SoundEvent> ZIPPER = register("case.zipper");
    public static final RegistryObject<SoundEvent> TYPEWRITER_BELL = register("typewriter.bell");
    public static final RegistryObject<SoundEvent> TYPEWRITER_CARRIAGE = register("typewriter.carriage");

    /** Folha de papel sendo arrancada. */
    public static final RegistryObject<SoundEvent> PAGE_TEAR = register("page.tear");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(CloseLook.id(name)));
    }

    private ModSounds() {
    }
}
