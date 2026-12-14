package br.com.closelook.client.lab;

import br.com.closelook.CloseLook;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Quem pôs um produto numa comida (ou fez um comprimido) vê o que pôs; os outros precisam descobrir no laboratório. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LabTooltips {
    private LabTooltips() {
    }

    private static boolean me(String by) {
        var p = Minecraft.getInstance().player;
        return p != null && !by.isEmpty() && by.equals(p.getName().getString());
    }

    public static boolean madeByMe(ItemStack s) {
        return me(Drink.filler(s));
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        if (!TablewareItem.isFood(e.getItemStack())) return;
        for (Drink.Additive a : Drink.additives(e.getItemStack()))
            if (me(a.by())) e.getToolTip().add(Component.translatable("closelook.chem.you_put", a.drink().getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
    }
}
