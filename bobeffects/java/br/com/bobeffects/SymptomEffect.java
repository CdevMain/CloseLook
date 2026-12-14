package br.com.bobeffects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Efeito que só muda o que se vê; quem desenha é o cliente. */
public class SymptomEffect extends MobEffect {
    public final Symptom symptom;

    public SymptomEffect(Symptom s) {
        super(s == Symptom.CALM ? MobEffectCategory.BENEFICIAL : MobEffectCategory.HARMFUL, s.color);
        symptom = s;
        if (s == Symptom.EUPHORIA) addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                "6f1d2c55-8c0e-4d0e-9a5c-3f2b6f7f1a01", 0.15, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    /** Leite não conserta os olhos de ninguém. */
    @Override
    public List<ItemStack> getCurativeItems() {
        return symptom == Symptom.MYOPIA ? List.of() : super.getCurativeItems();
    }
}
