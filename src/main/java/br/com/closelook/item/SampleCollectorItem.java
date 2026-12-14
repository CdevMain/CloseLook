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
 * Coletor de amostras. Clique em qualquer bebida, comida ou recipiente (na outra mão ou deixado na mesa), num bolo ou torta
 * servidos, ou num líquido do mundo: gasta um coletor e dá uma amostra com código. O conteúdo só aparece depois do analisador de laboratório. Com a lupa no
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
        if (!br.com.closelook.core.LabService.collectable(other)) return pool(level, player, hand, self);
        if (player instanceof ServerPlayer sp) br.com.closelook.core.LabService.collect(sp, self, other);
        // Relê a mão: no último da pilha, o que foi entregue pode ter caído nela mesma.
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Mirando água, lava ou o líquido de outro mod: coleta dele. */
    private static InteractionResultHolder<ItemStack> pool(Level level, Player player, InteractionHand hand, ItemStack self) {
        var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return InteractionResultHolder.pass(self);
        var fluid = level.getFluidState(hit.getBlockPos());
        if (fluid.isEmpty()) return InteractionResultHolder.pass(self);
        ItemStack what = fluid.is(net.minecraft.tags.FluidTags.WATER)
                ? net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(net.minecraft.world.item.Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER)
                : new ItemStack(fluid.getType().getBucket());
        if (what.isEmpty()) return InteractionResultHolder.pass(self);
        if (player instanceof ServerPlayer sp) br.com.closelook.core.LabService.collectFrom(sp, self, what, SampleItem.Source.POOL);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.closelook.sample_collector.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
