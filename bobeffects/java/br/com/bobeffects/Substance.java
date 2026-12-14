package br.com.bobeffects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;

/** O que pode viciar. Cada uma tem um efeito próprio de dependência, que o exame de sangue encontra e o antídoto tira. */
public enum Substance {
    LEAF("leaf", Symptom.CALM, 0x7FB59A), CANDY("candy", Symptom.EUPHORIA, 0xE86AB0), CRYSTAL("crystal", Symptom.HALLUCINATION, 0x7A4AD8),
    ALCOHOL("alcohol", Symptom.DRUNK, 0xD8A23C), MEDICINE("medicine", null, 0xD8DCE4);

    public final String id;
    /** O que ela faz sentir; nulo para remédio, que pode ser qualquer um. */
    @Nullable
    public final Symptom feeling;
    public final int color;

    Substance(String id, @Nullable Symptom feeling, int color) {
        this.id = id;
        this.feeling = feeling;
        this.color = color;
    }

    public RegistryObject<MobEffect> effect() {
        return BobEffects.DEPENDENCE.get(this);
    }

    /** De que substância é este efeito; nulo se não vicia. */
    @Nullable
    public static Substance of(MobEffect e) {
        if (e instanceof DependenceEffect) return null;
        for (Substance s : values()) if (s.feeling != null && BobEffects.EFFECTS.get(s.feeling).get() == e) return s;
        return e.getCategory() == MobEffectCategory.BENEFICIAL ? MEDICINE : null;
    }
}
