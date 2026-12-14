package br.com.closelook.money;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Ficha de cassino. */
public class ChipItem extends Item {
    public final Money.Unit unit;

    public ChipItem(Money.Unit unit) {
        super(new Properties());
        this.unit = unit;
    }

    @Override
    public Component getName(ItemStack s) {
        return Component.translatable("closelook.chip", Money.text(unit.cents()));
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        if (s.getCount() > 1) out.add(Component.translatable("closelook.money.total", Money.text(unit.cents() * s.getCount())).withStyle(ChatFormatting.GRAY));
    }
}
