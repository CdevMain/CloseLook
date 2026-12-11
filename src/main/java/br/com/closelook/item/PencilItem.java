package br.com.closelook.item;

import br.com.closelook.audio.Cassette;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Lápis: com uma fita na outra mão, segurar o botão direito gira o rolo e rebobina a fita (mais devagar que o
 * gravador), com o chiado do rebobinar. Solta antes do fim: a fita fica onde parou.
 */
public class PencilItem extends Item {
    public PencilItem(Properties props) {
        super(props);
    }

    /** A fita na outra mão (vazia se não houver). */
    public static ItemStack tapeInOtherHand(LivingEntity e, InteractionHand pencilHand) {
        ItemStack other = e.getItemInHand(pencilHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        return Cassette.is(other) ? other : ItemStack.EMPTY;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pencil = player.getItemInHand(hand);
        ItemStack tape = tapeInOtherHand(player, hand);
        if (tape.isEmpty()) return InteractionResultHolder.pass(pencil);
        if (!Cassette.needsRewind(tape)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("closelook.pencil.already_rewound"), true);
            return InteractionResultHolder.fail(pencil);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(pencil);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack pencil, int remaining) {
        ItemStack tape = tapeInOtherHand(user, user.getUsedItemHand());
        if (tape.isEmpty()) {
            user.releaseUsingItem();
            return;
        }
        if (level.isClientSide) return;
        int head = Math.max(0, Cassette.head(tape) - Cassette.PENCIL_MS_PER_TICK);
        Cassette.setHead(tape, head);
        if (remaining % 5 == 0)
            level.playSound(null, user.getX(), user.getY(), user.getZ(), Cassette.rewindSound(), SoundSource.PLAYERS, 0.35f, 1.5f);
        if (head == 0) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.PLAYERS, 0.6f, 0.8f);
            if (user instanceof Player p) p.displayClientMessage(Component.translatable("closelook.pencil.rewound"), true);
            user.releaseUsingItem();
        }
    }

    /** Agachado, clique em cima de uma mesa: deixa o lápis deitado ali. */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.closelook.pencil.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
