package br.com.bobeffects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

import java.util.List;
import java.util.function.Consumer;

/**
 * Um dos dezesseis lugares para doenças. É um efeito comum: aparece no sangue, vira extrato e antídoto no Close Look e
 * funciona em qualquer mod. O nome, a cor e o desenho vêm de quem criou.
 */
public class DiseaseEffect extends MobEffect {
    public final int slot;

    public DiseaseEffect(int slot) {
        super(MobEffectCategory.HARMFUL, 0x6E8F4A);
        this.slot = slot;
    }

    /**
     * Só quem teve o diagnóstico lê o nome (que, escrito por alguém, não tem tradução: o jogo mostra a chave, que é ele).
     * O servidor nunca põe o nome num item: guarda a chave, e cada cliente decide o que sabe.
     */
    @Override
    public String getDescriptionId() {
        Disease d = Diseases.get(slot);
        if (d == null) return super.getDescriptionId();
        return net.minecraftforge.fml.util.thread.EffectiveSide.get().isClient() && Diagnosis.shown(slot) ? d.name() : Diagnosis.UNKNOWN;
    }

    @Override
    public int getColor() {
        Disease d = Diseases.get(slot);
        return d == null ? super.getColor() : d.color();
    }

    /** Leite só cura se for a cura escolhida. */
    @Override
    public List<ItemStack> getCurativeItems() {
        return List.of();
    }

    @Override
    public void initializeClient(Consumer<IClientMobEffectExtensions> out) {
        out.accept(new br.com.bobeffects.client.DiseaseIcon(slot));
    }
}
