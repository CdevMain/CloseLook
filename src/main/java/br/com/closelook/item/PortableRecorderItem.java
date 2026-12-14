package br.com.closelook.item;

import br.com.closelook.audio.Cassette;
import br.com.closelook.audio.CassetteTier;
import br.com.closelook.menu.RecorderMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Gravador portátil. Na mão, o botão direito abre a tela; agachado (Shift + botão direito) coloca no chão. Grava e toca
 * nos dois casos, e também no slot do Curios, acompanhando quem o leva. Tingível com corantes.
 */
public class PortableRecorderItem extends BlockItem implements DyeableLeatherItem {
    public static final int DEFAULT_COLOR = 0x3A3A3E;

    public PortableRecorderItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public int getColor(ItemStack stack) {
        CompoundTag display = stack.getTagElement("display");
        return display != null && display.contains("color", 99) ? display.getInt("color") : DEFAULT_COLOR;
    }

    public static ItemStack tape(ItemStack recorder) {
        CompoundTag be = recorder.getTagElement("BlockEntityTag");
        return be != null && be.contains("Tape") ? ItemStack.of(be.getCompound("Tape")) : ItemStack.EMPTY;
    }

    public static void setTape(ItemStack recorder, ItemStack tape) {
        if (tape.isEmpty()) {
            CompoundTag be = recorder.getTagElement("BlockEntityTag");
            if (be != null) {
                be.remove("Tape");
                if (be.isEmpty()) recorder.removeTagKey("BlockEntityTag");
            }
            return;
        }
        recorder.getOrCreateTagElement("BlockEntityTag").put("Tape", tape.save(new CompoundTag()));
    }

    /** A fita andando muda o item todo segundo: a mão não fica subindo e descendo por isso. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || old.getItem() != now.getItem();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) RecorderMenu.openItem(sp, hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player p = ctx.getPlayer();
        // Só agachado coloca no chão; sem agachar abre a tela da fita.
        if (p != null && !p.isShiftKeyDown()) {
            if (!ctx.getLevel().isClientSide && p instanceof ServerPlayer sp) RecorderMenu.openItem(sp, ctx.getHand());
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }
        return super.useOn(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        ItemStack tape = tape(stack);
        if (tape.isEmpty()) tooltip.add(Component.translatable("closelook.recorder.tooltip.empty").withStyle(ChatFormatting.GRAY));
        else {
            CassetteTier t = Cassette.tier(tape);
            String label = Cassette.label(tape);
            tooltip.add(Component.translatable("closelook.recorder.tooltip.tape", tape.getHoverName(),
                    CassetteTier.clock(Cassette.length(tape)), CassetteTier.clock(t == null ? 0 : t.capacityMs)).withStyle(ChatFormatting.GRAY));
            if (!label.isEmpty()) tooltip.add(Component.literal("\u201C" + label + "\u201D").withStyle(ChatFormatting.WHITE));
        }
        tooltip.add(Component.translatable("item.closelook.portable_recorder.tooltip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
