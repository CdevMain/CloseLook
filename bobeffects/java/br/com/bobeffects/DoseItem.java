package br.com.bobeffects;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;

/** Algo que se come e que aos poucos vicia: bolinho, crepe, balinha e cristal. */
public class DoseItem extends Item {
    private final Substance substance;
    private final double amount;

    public DoseItem(Substance s, double amount, Properties props) {
        super(props);
        substance = s;
        this.amount = amount;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
        if (who instanceof Player p) Habits.use(p, substance, amount);
        return super.finishUsingItem(s, level, who);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable(getDescriptionId() + ".hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    /** A folha: planta-se como as frutinhas doces e, comida crua, acalma um pouco. */
    public static class Leaf extends ItemNameBlockItem {
        public Leaf(Block bush, Properties props) {
            super(bush, props);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
            if (who instanceof Player p) Habits.use(p, Substance.LEAF, 3);
            return super.finishUsingItem(s, level, who);
        }

        @Override
        public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
            out.add(Component.translatable(getDescriptionId() + ".hint").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        }
    }
}
