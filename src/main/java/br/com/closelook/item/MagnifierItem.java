package br.com.closelook.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Lupa: com ela no inventário, a tela de documentos ganha a lente (o cursor vira um círculo que amplia o que está
 * embaixo e realça as variações de carimbos e assinaturas) e o modo comparar (duas páginas lado a lado).
 */
public class MagnifierItem extends Item {
    public MagnifierItem(Properties props) {
        super(props);
    }

    public static boolean has(Player p) {
        if (p == null) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).getItem() instanceof MagnifierItem) return true;
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.closelook.magnifier.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
