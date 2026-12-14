package br.com.bobeffects;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.List;

/**
 * O costume de cada um com cada substância, de 0 a 100. Cada uso soma; o tempo sem usar tira. Passou de
 * {@link #HOOKED}, a pessoa fica dependente, e aí a falta vira abstinência: desejo, depois dor e pânico, depois vômito e
 * fraqueza. Passa sozinha quando o costume cai abaixo de {@link #FREE}, com muita paciência, ou na hora com o antídoto
 * feito do sangue de quem tem.
 */
public final class Habits {
    public static final String RESISTANCE = "addiction_resistance";
    public static final double HOOKED = 50, FREE = 10;
    private static final int MINUTE = 20 * 60;
    private static final String KEY = "bobeffects_habits";

    private Habits() {
    }

    private static CompoundTag all(Player p) {
        CompoundTag data = p.getPersistentData();
        // o que fica neste compartimento o Forge guarda mesmo quando a pessoa morre
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, kept);
        if (!kept.contains(KEY)) kept.put(KEY, new CompoundTag());
        return kept.getCompound(KEY);
    }

    private static CompoundTag of(Player p, Substance s) {
        CompoundTag all = all(p);
        if (!all.contains(s.id)) all.put(s.id, new CompoundTag());
        return all.getCompound(s.id);
    }

    public static double level(Player p, Substance s) {
        return all(p).getCompound(s.id).getDouble("level");
    }

    public static boolean hooked(Player p, Substance s) {
        return p.hasEffect(s.effect().get());
    }

    private static boolean immune(Player p, Substance s) {
        return !BobConfig.ADDICTION.get() || p.getTags().contains(RESISTANCE) || s == Substance.ALCOHOL && p.getTags().contains(Drinks.RESISTANCE);
    }

    /** Usou: alivia a falta e aumenta o costume. */
    public static void use(Player p, Substance s, double amount) {
        if (p.level().isClientSide || immune(p, s)) return;
        CompoundTag t = of(p, s);
        t.putDouble("level", Math.min(100, t.getDouble("level") + amount * BobConfig.ADDICTION_SPEED.get()));
        t.putInt("since", 0);
        if (!hooked(p, s)) return;
        for (Symptom x : List.of(Symptom.CHILLS, Symptom.PAIN, Symptom.PANIC)) {
            MobEffectInstance e = p.getEffect(BobEffects.EFFECTS.get(x).get());
            if (e != null && !e.isInfiniteDuration()) p.removeEffect(e.getEffect());
        }
        say(p, "bobeffects.habit.relief", s, ChatFormatting.GRAY);
    }

    /** Um extrato tomado em comprimido, injeção, copo ou comida. */
    public static void dose(Player p, List<MobEffectInstance> effects) {
        for (MobEffectInstance e : effects) {
            Substance s = Substance.of(e.getEffect());
            if (s == null) continue;
            use(p, s, switch (s) {
                case LEAF -> 8;
                case CANDY -> 30;
                case CRYSTAL -> 40;
                default -> 14;
            });
            if (s == Substance.MEDICINE && !immune(p, s)) of(p, s).putString("which", String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(e.getEffect())));
        }
    }

    /** No sangue de quem depende de um remédio fica um rastro dele. */
    public static List<MobEffectInstance> trace(LivingEntity who) {
        if (!(who instanceof Player p) || !hooked(p, Substance.MEDICINE)) return List.of();
        ResourceLocation id = ResourceLocation.tryParse(of(p, Substance.MEDICINE).getString("which"));
        MobEffect e = id == null ? null : ForgeRegistries.MOB_EFFECTS.getValue(id);
        return e == null ? List.of() : List.of(new MobEffectInstance(e, 200));
    }

    public static void clear(Player p, Substance s) {
        all(p).remove(s.id);
        p.removeEffect(s.effect().get());
    }

    /** Põe o costume num ponto certo (comando e testes). */
    public static void set(Player p, Substance s, double level) {
        of(p, s).putDouble("level", Math.max(0, Math.min(100, level)));
        of(p, s).putInt("since", 0);
        update(p, s);
    }

    /** Depois de renascer, a dependência continua: o efeito volta antes de alguém achar que foi curada. */
    public static void restore(Player p) {
        for (Substance s : Substance.values()) if (all(p).getCompound(s.id).getBoolean("hooked")) hook(p, s);
    }

    private static void hook(Player p, Substance s) {
        p.addEffect(new MobEffectInstance(s.effect().get(), MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
    }

    /** Uma vez por segundo, para cada pessoa. */
    public static void tick(Player p) {
        for (Substance s : Substance.values()) {
            MobEffectInstance e = p.getEffect(s.effect().get());
            if (!all(p).contains(s.id) && (e == null || !e.isInfiniteDuration())) continue;
            if (immune(p, s)) {
                clear(p, s);
                continue;
            }
            CompoundTag t = of(p, s);
            // posto por comando (/effect ... infinite): vale como dependência de verdade
            if (e != null && e.isInfiniteDuration() && !t.getBoolean("hooked")) {
                t.putBoolean("hooked", true);
                t.putDouble("level", Math.max(60, t.getDouble("level")));
            }
            // o efeito sumiu sem ser por nós: antídoto ou comando. Curado.
            if (e == null && t.getBoolean("hooked")) {
                all(p).remove(s.id);
                say(p, "bobeffects.habit.cured", s, ChatFormatting.GREEN);
                continue;
            }
            t.putDouble("level", t.getDouble("level") - BobConfig.RECOVERY.get() / 60);
            t.putInt("since", t.getInt("since") + 20);
            if (!update(p, s)) continue;
            int stage = stage(t.getInt("since"), t.getDouble("level"));
            int every = stage == 1 ? 60 : stage == 2 ? 40 : 30;
            if (stage > 0 && !p.isCreative() && !p.isSpectator() && !p.hasEffect(BobEffects.EFFECTS.get(Symptom.CALM).get()) && p.getRandom().nextInt(every) == 0)
                withdraw(p, s, stage);
        }
    }

    /** Vira ou deixa de ser dependente conforme o costume; devolve se é. */
    private static boolean update(Player p, Substance s) {
        CompoundTag t = of(p, s);
        double level = t.getDouble("level");
        boolean was = t.getBoolean("hooked");
        if (!was && level >= HOOKED) {
            t.putBoolean("hooked", true);
            hook(p, s);
            say(p, "bobeffects.habit.hooked", s, ChatFormatting.GOLD);
            return true;
        }
        if (was && level < FREE) {
            clear(p, s);
            say(p, "bobeffects.habit.free", s, ChatFormatting.GREEN);
            return false;
        }
        if (!was && level <= 0) all(p).remove(s.id);
        return was;
    }

    /** 0: satisfeito; 1: com vontade; 2: passando mal; 3: em crise. Quanto maior o costume, menos tempo aguenta. */
    public static int stage(int since, double level) {
        double patience = (10 - 6 * Math.max(0, Math.min(1, (level - HOOKED) / (100 - HOOKED)))) * MINUTE;
        return since < patience ? 0 : since < patience + 2 * MINUTE ? 1 : since < patience + 5 * MINUTE ? 2 : 3;
    }

    /** Um momento ruim da abstinência. */
    public static void withdraw(Player p, Substance s, int stage) {
        feel(p, Symptom.CHILLS, 12, stage - 1);
        if (stage == 1) {
            say(p, "bobeffects.habit.craving", s, ChatFormatting.GRAY);
            return;
        }
        int luck = p.getRandom().nextInt(stage == 2 ? 3 : 4);
        if (luck == 0) {
            feel(p, Symptom.PANIC, 15, stage - 1);
            say(p, "bobeffects.habit.panic", s, ChatFormatting.DARK_RED);
        } else if (stage == 3 && luck == 1) {
            vomit(p);
        } else if (stage == 3 && luck == 2) {
            feel(p, Symptom.FAINTNESS, 12, 1);
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20 * 30, 0, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 15, 0, false, false, true));
        } else {
            feel(p, Symptom.PAIN, 12, stage - 2);
            say(p, "bobeffects.habit.agony", s, ChatFormatting.RED);
        }
    }

    private static void feel(Player p, Symptom s, int seconds, int level) {
        p.addEffect(new MobEffectInstance(BobEffects.EFFECTS.get(s).get(), 20 * seconds, Math.max(0, level), false, false, true));
    }

    public static void vomit(Player p) {
        feel(p, Symptom.DIZZINESS, 8, 0);
        p.getFoodData().setFoodLevel(Math.max(0, p.getFoodData().getFoodLevel() - 3));
        p.displayClientMessage(Component.translatable("bobeffects.habit.vomit").withStyle(ChatFormatting.DARK_GREEN), true);
        if (!(p.level() instanceof ServerLevel l)) return;
        var look = p.getLookAngle();
        var dust = new DustParticleOptions(new Vector3f(0.62f, 0.64f, 0.25f), 1.1f);
        for (int i = 0; i < 12; i++) {
            double f = 0.3 + i * 0.07;
            l.sendParticles(dust, p.getX() + look.x * f, p.getEyeY() - 0.2 - i * i * 0.008, p.getZ() + look.z * f, 3, 0.05, 0.05, 0.05, 0);
        }
        l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.9f, 0.55f);
        l.playSound(null, p.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    private static void say(Player p, String key, Substance s, ChatFormatting color) {
        p.displayClientMessage(Component.translatable(key, Component.translatable("bobeffects.substance." + s.id)).withStyle(color), true);
    }
}
