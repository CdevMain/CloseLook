package br.com.bobeffects;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/** O que se sente. O nome em inglês é o do efeito ({@code bobeffects:fever}) e o da etiqueta ({@code fever}). */
public enum Symptom {
    /** Vê embaçado; óculos corrigem. */
    MYOPIA("myopia", 0x9DB4C8),
    /** Calor nas bordas e o ar tremendo. */
    FEVER("fever", 0xE0703A),
    /** A vista balança e fica dobrada. */
    DIZZINESS("dizziness", 0x9A7BC8),
    /** Vermelho pulsando no ritmo do coração. */
    PAIN("pain", 0xB02A2A),
    /** Sem cor e a vista escurecendo e voltando. */
    FAINTNESS("faintness", 0x6E6A78),
    /** Frio nas bordas e tremedeira. */
    CHILLS("chills", 0x6FB8DC),
    /** Vista dobrada e lenta, e os pés que não vão reto. */
    DRUNK("drunk", 0xD8A23C),
    /** Crise de pânico: a vista fecha aos trancos, com o coração disparado. */
    PANIC("panic", 0x3A3A4A),
    /** Calmaria: alivia dor, pânico, febre e calafrio. */
    CALM("calm", 0x7FB59A),
    /** Cores acesas e passo leve. */
    EUPHORIA("euphoria", 0xE86AB0),
    /** Cores que giram, chão que ondula, sons e vultos que não existem. */
    HALLUCINATION("hallucination", 0x7A4AD8);

    /** Graus: {@code myopia}, {@code myopia_2} e {@code myopia_3}. */
    public static final int LEVELS = 3;

    public final String id;
    public final int color;

    Symptom(String id, int color) {
        this.id = id;
        this.color = color;
    }

    /** Quão forte a pessoa sente agora, de 0 a 1 (já contando os óculos). */
    public float felt(LivingEntity e) {
        MobEffectInstance i = e.getEffect(BobEffects.EFFECTS.get(this).get());
        if (i == null || this == MYOPIA && GlassesItem.wearing(e)) return 0;
        float f = Math.min(1, 0.5f + 0.25f * i.getAmplifier());
        boolean eased = (this == PAIN || this == PANIC || this == FEVER || this == CHILLS) && e.hasEffect(BobEffects.EFFECTS.get(CALM).get());
        return eased ? f * 0.35f : f;
    }

    /** Grau pedido pelas etiquetas do jogador: 0 nenhum, 1 a 3. */
    public int tagged(LivingEntity e) {
        for (int l = LEVELS; l > 1; l--) if (e.getTags().contains(id + "_" + l)) return l;
        return e.getTags().contains(id) ? 1 : 0;
    }
}
