package br.com.closelook.lab;

import br.com.closelook.CloseLook;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Vírus do microscópio no corpo de alguém. Os compostos da lâmina em que ele foi montado são os sintomas; os traços dele
 * dizem quanto dura, quando começa, a força e quantas doses de antídoto precisa. Só passa pelo sangue ou por injeção. Quem
 * sara, ou toma a vacina, não pega o mesmo outra vez.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID)
public final class Infection {
    private static final String KEY = "closelook_infections", IMMUNE = "closelook_immune";
    private static final int MAX = 4, MAX_IMMUNE = 24;

    private Infection() {
    }

    /** O mesmo vírus, com qualquer nome. */
    public static String id(Virus v) {
        return v.dna() + "/" + v.shape().ordinal() + "/" + v.body() + "/" + v.spots() + "/" + v.spikes() + "/" + v.count() + "/" + v.length();
    }

    // ------------------------------------------------------------------ o que os traços fazem

    public static int minutes(Virus v) {
        return 2 + v.traits()[0] / 6;
    }

    /** Força dos sintomas, a partir de 0. */
    public static int force(Virus v) {
        return v.traits()[1] >= 80 ? 2 : v.traits()[1] >= 55 ? 1 : 0;
    }

    /** Segundos até o primeiro sintoma. */
    public static int incubation(Virus v) {
        return 10 + v.traits()[2];
    }

    /** Doses de antídoto até sarar. */
    public static int doses(Virus v) {
        return v.traits()[3] >= 70 ? 3 : v.traits()[3] >= 45 ? 2 : 1;
    }

    // ------------------------------------------------------------------ pegar e sarar

    private static ListTag list(LivingEntity who) {
        return who.getPersistentData().getList(KEY, Tag.TAG_COMPOUND);
    }

    private static ListTag immune(LivingEntity who) {
        CompoundTag d = who.getPersistentData();
        if (who instanceof Player) d = d.getCompound(Player.PERSISTED_NBT_TAG);
        return d.getList(IMMUNE, Tag.TAG_STRING);
    }

    public static boolean immune(LivingEntity who, Virus v) {
        return immune(who).contains(StringTag.valueOf(id(v)));
    }

    private static void protect(LivingEntity who, String id) {
        ListTag l = immune(who).copy();
        l.remove(StringTag.valueOf(id));
        l.add(StringTag.valueOf(id));
        while (l.size() > MAX_IMMUNE) l.remove(0);
        CompoundTag d = who.getPersistentData();
        if (who instanceof Player) {
            if (!d.contains(Player.PERSISTED_NBT_TAG)) d.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
            d = d.getCompound(Player.PERSISTED_NBT_TAG);
        }
        d.put(IMMUNE, l);
    }

    /** Pega o vírus; falso se é imune, já tem este ou já tem vírus demais. */
    public static boolean infect(LivingEntity who, Virus v, List<MobEffect> symptoms) {
        if (immune(who, v)) return false;
        ListTag all = list(who);
        if (all.size() >= MAX) return false;
        for (int i = 0; i < all.size(); i++) if (id(Virus.load(all.getCompound(i).getCompound("virus"))).equals(id(v))) return false;
        CompoundTag t = new CompoundTag();
        t.put("virus", v.save());
        ListTag s = new ListTag();
        for (MobEffect e : symptoms) if (!e.isInstantenous()) s.add(StringTag.valueOf(Chemistry.id(e == MobEffects.WITHER ? MobEffects.POISON : e)));
        t.put("symptoms", s);
        t.putInt("doses", doses(v));
        all.add(t);
        who.getPersistentData().put(KEY, all);
        return true;
    }

    /** A vacina também acaba com o vírus em quem já está com ele. */
    public static void vaccinate(LivingEntity who, Virus v) {
        protect(who, id(v));
        ListTag all = list(who);
        for (int i = all.size() - 1; i >= 0; i--) if (id(Virus.load(all.getCompound(i).getCompound("virus"))).equals(id(v))) end(who, all, i);
        say(who, Component.translatable("closelook.virus.vaccinated").withStyle(ChatFormatting.GREEN));
    }

    /** Uma dose de antídoto: precisa curar todos os sintomas do vírus. */
    public static void treat(LivingEntity who, List<MobEffect> cures) {
        ListTag all = list(who);
        for (int i = all.size() - 1; i >= 0; i--) {
            CompoundTag t = all.getCompound(i);
            List<MobEffect> s = symptoms(t);
            if (s.isEmpty() || !cures.containsAll(s)) continue;
            int left = t.getInt("doses") - 1;
            t.putInt("doses", left);
            if (left > 0) say(who, Component.translatable("closelook.virus.treating", left).withStyle(ChatFormatting.YELLOW));
            else {
                end(who, all, i);
                say(who, Component.translatable("closelook.virus.cured").withStyle(ChatFormatting.GREEN));
            }
        }
    }

    private static void end(LivingEntity who, ListTag all, int i) {
        CompoundTag t = all.getCompound(i);
        protect(who, id(Virus.load(t.getCompound("virus"))));
        all.remove(i);
        if (all.isEmpty()) who.getPersistentData().remove(KEY);
        else who.getPersistentData().put(KEY, all);
        for (MobEffect e : symptoms(t)) {
            MobEffectInstance has = who.getEffect(e);
            if (has != null && !has.isInfiniteDuration() && has.getDuration() <= REFRESH) who.removeEffect(e);
        }
    }

    private static void say(LivingEntity who, Component text) {
        if (who instanceof Player p) p.displayClientMessage(text, true);
    }

    private static List<MobEffect> symptoms(CompoundTag t) {
        List<MobEffect> out = new ArrayList<>();
        ListTag l = t.getList("symptoms", Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) {
            MobEffect e = Chemistry.effect(l.getString(i));
            if (e != null) out.add(e);
        }
        return out;
    }

    /** O primeiro vírus no sangue desta pessoa, ou nulo. */
    @Nullable
    public static Virus in(LivingEntity who) {
        ListTag l = list(who);
        return l.isEmpty() ? null : Virus.load(l.getCompound(0).getCompound("virus"));
    }

    /** Sintomas do primeiro vírus, mesmo antes de aparecerem: o exame de sangue já os mostra. */
    public static List<MobEffect> carried(LivingEntity who) {
        ListTag l = list(who);
        return l.isEmpty() ? List.of() : symptoms(l.getCompound(0));
    }

    // ------------------------------------------------------------------ o tempo passa

    private static final int REFRESH = 20 * 12;

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent e) {
        LivingEntity who = e.getEntity();
        if (who.tickCount % 20 == 3 && !who.level().isClientSide && who.isAlive() && who.getPersistentData().contains(KEY)) second(who);
    }

    /** Um segundo de doença. */
    public static void second(LivingEntity who) {
        ListTag all = list(who);
        for (int i = all.size() - 1; i >= 0; i--) {
            CompoundTag t = all.getCompound(i);
            Virus v = Virus.load(t.getCompound("virus"));
            int age = t.getInt("age") + 1;
            t.putInt("age", age);
            if (age < incubation(v)) continue;
            if (age >= incubation(v) + minutes(v) * 60) {
                end(who, all, i);
                continue;
            }
            for (MobEffect s : symptoms(t)) {
                MobEffectInstance has = who.getEffect(s);
                if (has != null && (has.isInfiniteDuration() || has.getAmplifier() > force(v) || has.getAmplifier() == force(v) && has.getDuration() > REFRESH - 40)) continue;
                // o veneno recomeça a contar a cada renovação e nunca morderia: renova-se quando está acabando
                if (has != null && s == MobEffects.POISON && has.getDuration() > 20) continue;
                who.addEffect(new MobEffectInstance(s, REFRESH, force(v), false, false, true));
            }
        }
    }
}
