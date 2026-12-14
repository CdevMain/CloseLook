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
        return br.com.closelook.core.DeskTools.has(p, s -> s.getItem() instanceof MagnifierItem);
    }

    /** Agachado, clique em cima de uma mesa: deixa a lupa ali (continua valendo para quem lê por perto). */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.closelook.magnifier.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
