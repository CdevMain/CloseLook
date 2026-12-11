package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, CloseLook.MODID);

    /** Fumaça fininha do charuto (bem menor que a do vanilla): sobe devagar, alarga um pouco e some. */
    public static final RegistryObject<SimpleParticleType> CIGAR_SMOKE = PARTICLES.register("cigar_smoke", () -> new SimpleParticleType(false));

    private ModParticles() {
    }
}
