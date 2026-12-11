package br.com.closelook.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** Fiozinho de fumaça: pequeno, cinza-claro, translúcido; sobe ondulando, alarga um pouco e desaparece. */
public class CigarSmokeParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float startSize;
    private final float wobble;

    protected CigarSmokeParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.xd = dx + (random.nextFloat() - 0.5f) * 0.002;
        this.yd = Math.max(dy, 0.004) + random.nextFloat() * 0.004;
        this.zd = dz + (random.nextFloat() - 0.5f) * 0.002;
        this.gravity = -0.0006f;
        this.friction = 0.96f;
        this.hasPhysics = false;
        this.lifetime = 40 + random.nextInt(30);
        this.startSize = 0.018f + random.nextFloat() * 0.012f;
        this.quadSize = startSize;
        this.wobble = random.nextFloat() * 6.28f;
        float g = 0.78f + random.nextFloat() * 0.12f;
        setColor(g, g, g);
        this.alpha = 0.55f;
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) return;
        float t = (float) age / lifetime;
        quadSize = startSize * (1f + t * 1.6f);
        alpha = 0.55f * (1f - t) * (1f - t);
        // ondula de leve, como fumaça de charuto em ar parado
        xd += Math.sin(wobble + age * 0.25f) * 0.0004;
        zd += Math.cos(wobble + age * 0.21f) * 0.0004;
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new CigarSmokeParticle(level, x, y, z, dx, dy, dz, sprites);
        }
    }
}
