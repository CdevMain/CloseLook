package br.com.bobeffects;

import br.com.closelook.api.DrinkRules;
import br.com.closelook.api.LabExtras;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.List;

/** Liga as regras das bebidas ao painel e aos copos do Close Look. Só é carregada quando ele está instalado. */
final class CloseLookBridge implements DrinkRules {
    static void connect() {
        ACTIVE[0] = new CloseLookBridge();
    }

    static net.minecraft.world.item.Item cigarette(boolean butt) {
        return new JointItem(butt, new net.minecraft.world.item.Item.Properties());
    }

    /** A química: com os efeitos já registrados. */
    static void chemistry() {
        MobEffect calm = BobEffects.EFFECTS.get(Symptom.CALM).get(), euphoria = BobEffects.EFFECTS.get(Symptom.EUPHORIA).get(),
                hallucination = BobEffects.EFFECTS.get(Symptom.HALLUCINATION).get(), drunk = BobEffects.EFFECTS.get(Symptom.DRUNK).get();
        // a folha fervida dá o extrato calmo; fervido de novo, o da balinha; de novo, o do cristal
        LabExtras.REBOIL.put(calm, euphoria);
        LabExtras.REBOIL.put(euphoria, hallucination);
        LabExtras.PRESSES.add(new LabExtras.Press(() -> Items.SUGAR, () -> euphoria, () -> new ItemStack(BobEffects.CANDY.get(), 4)));
        LabExtras.PRESSES.add(new LabExtras.Press(() -> Items.AMETHYST_SHARD, () -> hallucination, () -> new ItemStack(BobEffects.CRYSTAL.get(), 2)));
        // no microscópio, a dependência tem as cores do que a causou
        for (Substance s : Substance.values()) if (s.feeling != null) LabExtras.SAME_COLORS.put(s.effect().get(), BobEffects.EFFECTS.get(s.feeling).get());
        LabExtras.CONTENTS.add(s -> s.is(BobEffects.CIGARETTE.get()) || s.is(BobEffects.DRIED_MISTLEAF.get()) ? List.of(new MobEffectInstance(calm, 20 * 60))
                : Drinks.alcoholic(s.getItem()) ? List.of(new MobEffectInstance(drunk, 20 * 60)) : List.of());
        LabExtras.BLOOD.add(Habits::trace);
        LabExtras.DOSES.add(Habits::dose);
        LabExtras.TAKEN.add(Diseases::consumed);
        Diagnosis.papers = br.com.closelook.api.Papers::text;
        LabExtras.EXAMS.add(Diagnosis::examined);
        LabExtras.DISEASES.add(e -> {
            Disease d = e instanceof DiseaseEffect x ? Diseases.get(x.slot) : null;
            return d == null ? null : Diagnosis.recognized(((DiseaseEffect) e).slot) ? Component.literal(d.name()) : Component.translatable(Diagnosis.UNKNOWN);
        });
    }

    @Override
    public List<String> drinks(MinecraftServer server) {
        return Drinks.get(server).all();
    }

    @Override
    public Rule rule(MinecraftServer server, String drink) {
        Drinks.Rule r = Drinks.get(server).rule(drink);
        return new Rule(r.chance(), r.strength(), r.extra());
    }

    @Override
    public void set(MinecraftServer server, String drink, @Nullable Rule r) {
        Drinks.get(server).set(drink, r == null ? null : new Drinks.Rule(r.chance(), r.strength(), r.extra()));
    }

    @Override
    public List<String> extras() {
        return Drinks.extras();
    }

    @Override
    public Component extraName(String extra) {
        return Component.translatable(extra.isEmpty() ? "bobeffects.drink.nothing" : "effect.bobeffects." + extra);
    }

    @Override
    public void openDiseases(net.minecraft.server.level.ServerPlayer p) {
        Network.open(p);
    }

    @Override
    public void drank(Player p, ItemStack drink) {
        Diseases.consumed(p, drink);
        Drinks.drank(p, drink.getItem());
    }
}
