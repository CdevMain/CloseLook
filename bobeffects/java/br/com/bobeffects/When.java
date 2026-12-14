package br.com.bobeffects;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

import java.util.Locale;

/** Quando um efeito da doença aparece: sempre, ou só com certo clima, hora ou lugar. */
public enum When {
    ALWAYS, RAIN, SOAKED, STORM, WATER, MORNING, AFTERNOON, DAY, NIGHT, SUN, DARK, COLD, HOT;

    /** Hora do dia: o sol nasce em 23500 e se põe em 12500; o meio-dia é 6000. */
    private static final int DAWN = 23500, NOON = 6000, DUSK = 12500;

    public boolean now(LivingEntity who) {
        if (this == ALWAYS) return true;
        Level l = who.level();
        BlockPos at = BlockPos.containing(who.getEyePosition());
        return switch (this) {
            case RAIN -> l.isRaining() && l.getBiome(at).value().hasPrecipitation();
            case SOAKED -> l.isRainingAt(at);
            case STORM -> l.isThundering() && l.getBiome(at).value().hasPrecipitation();
            case WATER -> who.isInWater();
            case SUN -> hour(l, DAWN, DUSK) && !l.isRaining() && l.canSeeSky(at);
            case DARK -> Math.max(l.getBrightness(LightLayer.BLOCK, at), l.getBrightness(LightLayer.SKY, at) - (l.dimensionType().hasSkyLight() ? l.getSkyDarken() : 15)) < 5;
            case COLD -> l.getBiome(at).value().coldEnoughToSnow(at) || who.isInPowderSnow;
            case HOT -> l.dimensionType().ultraWarm() || l.getBiome(at).value().getBaseTemperature() >= 1.5f || who.isOnFire();
            case MORNING -> hour(l, DAWN, NOON);
            case AFTERNOON -> hour(l, NOON, DUSK);
            case DAY -> hour(l, DAWN, DUSK);
            case NIGHT -> hour(l, DUSK, DAWN);
            case ALWAYS -> true;
        };
    }

    /** Está entre {@code from} e {@code to}, mesmo virando a meia-noite? No Nether e no End não há hora. */
    private static boolean hour(Level l, int from, int to) {
        if (l.dimensionType().hasFixedTime()) return false;
        int t = (int) Math.floorMod(l.getDayTime(), 24000L);
        return from < to ? t >= from && t < to : t >= from || t < to;
    }

    public Component label() {
        return Component.translatable("bobeffects.disease.when." + name().toLowerCase(Locale.ROOT));
    }

    /** Curto, para o botão. */
    public Component brief() {
        return Component.translatable("bobeffects.disease.when." + name().toLowerCase(Locale.ROOT) + ".short");
    }
}
