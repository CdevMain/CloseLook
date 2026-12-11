package br.com.closelook.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Coletor de amostras. Clique num copo/xícara/taça, frasco ou tubo de ensaio (na outra mão ou deixado na mesa): gasta
 * um coletor e dá uma amostra com código. O conteúdo só aparece depois do analisador de laboratório. Com a lupa no
 * inventário, coleta também digitais em papéis de lore (na tela do documento).
 */
public class SampleCollectorItem extends Item {
    public SampleCollectorItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack self = player.getItemInHand(hand);
        ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!(other.getItem() instanceof DrinkwareItem) && !(other.getItem() instanceof LiquidVesselItem))
            return InteractionResultHolder.pass(self);
        if (player instanceof ServerPlayer sp) br.com.closelook.core.LabService.collect(sp, self, other);
        return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.closelook.sample_collector.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
