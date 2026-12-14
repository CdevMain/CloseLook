package br.com.bobeffects;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Seda: com fumo na outra mão, segurar o botão enrola. A folha se abre, recebe o fumo, dobra e fecha; soltar antes do
 * fim desiste sem gastar nada.
 */
public class RollingPaperItem extends Item {
    public static final int TICKS = 70, STAGES = 5;

    public RollingPaperItem(Properties props) {
        super(props);
    }

    private static InteractionHand other(InteractionHand h) {
        return h == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** Em que ponto está quem enrola: 0 parada; de 1 (aberta com pouco fumo) a {@link #STAGES} (quase fechada). */
    public static int stage(ItemStack s, @Nullable LivingEntity who) {
        if (who == null || !who.isUsingItem() || who.getUseItem() != s) return 0;
        return 1 + Math.min(STAGES - 1, (TICKS - who.getUseItemRemainingTicks()) * STAGES / TICKS);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (!p.getItemInHand(other(hand)).is(BobEffects.DRIED_MISTLEAF.get())) {
            if (!level.isClientSide) p.displayClientMessage(Component.translatable("item.bobeffects.rolling_paper.need").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.pass(s);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return TICKS;
    }

    @Override
    public void onUseTick(Level level, LivingEntity who, ItemStack s, int left) {
        // trocou o fumo de mão no meio: para
        if (!who.getItemInHand(other(who.getUsedItemHand())).is(BobEffects.DRIED_MISTLEAF.get())) {
            who.stopUsingItem();
            return;
        }
        int done = TICKS - left;
        if (level.isClientSide) {
            // um farelo de fumo cai enquanto a seda ainda está aberta
            if (done < TICKS * 3 / 5 && done % 5 == 0) {
                Vec3 at = who.getEyePosition().add(who.getLookAngle().scale(0.5)).add(0, -0.25, 0);
                level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(BobEffects.DRIED_MISTLEAF.get())), at.x, at.y, at.z, 0, 0.02, 0);
            }
        } else if (done % 10 == 5)
            level.playSound(null, who.blockPosition(), done < TICKS * 2 / 5 ? SoundEvents.GRASS_HIT : SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.35f, 1.5f + done / 100f);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
        if (!(who instanceof Player p)) return s;
        InteractionHand used = p.getItemInHand(InteractionHand.OFF_HAND) == s ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack filling = p.getItemInHand(other(used));
        if (!filling.is(BobEffects.DRIED_MISTLEAF.get())) return s;
        if (level.isClientSide) return s;
        if (!p.getAbilities().instabuild) {
            s.shrink(1);
            filling.shrink(1);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.7f);
        ItemStack made = new ItemStack(BobEffects.CIGARETTE.get());
        if (s.isEmpty()) return made;
        if (!p.getInventory().add(made)) p.drop(made, false);
        if (p instanceof ServerPlayer sp) sp.inventoryMenu.broadcastChanges();
        return s;
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(br.com.bobeffects.client.RollingHands.INSTANCE);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        out.add(Component.translatable("item.bobeffects.rolling_paper.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
