package br.com.bobeffects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientMobEffectExtensions;

import java.util.List;
import java.util.function.Consumer;

/** Dependência de uma substância. Quem tem não vê ícone nenhum: descobre pelos sintomas e pelo exame de sangue. */
public class DependenceEffect extends MobEffect {
    public final Substance substance;

    public DependenceEffect(Substance s) {
        super(MobEffectCategory.HARMFUL, s.color);
        substance = s;
    }

    /** Leite não cura vício. */
    @Override
    public List<ItemStack> getCurativeItems() {
        return List.of();
    }

    @Override
    public void initializeClient(Consumer<IClientMobEffectExtensions> consumer) {
        consumer.accept(new IClientMobEffectExtensions() {
            @Override
            public boolean isVisibleInInventory(MobEffectInstance i) {
                return false;
            }

            @Override
            public boolean isVisibleInGui(MobEffectInstance i) {
                return false;
            }
        });
    }
}
