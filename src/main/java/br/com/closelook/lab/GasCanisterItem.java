package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Botijãozinho que alimenta o bico de gás. A barra mostra quanto resta; carvão na outra mão enche de novo. */
public class GasCanisterItem extends Item {
    /** Segundos de chama num botijão cheio, e quanto cada carvão devolve. */
    public static final int SECONDS = 600, REFILL = 200;

    public GasCanisterItem(Properties props) {
        super(props);
    }

    private static int used(ItemStack s) {
        return s.getTag() == null ? 0 : Math.max(0, Math.min(SECONDS, s.getTag().getInt("used")));
    }

    public static int left(ItemStack s) {
        return s.getItem() instanceof GasCanisterItem ? SECONDS - used(s) : 0;
    }

    public static void set(ItemStack s, int seconds) {
        int used = SECONDS - Math.max(0, Math.min(SECONDS, seconds));
        if (used == 0) s.removeTagKey("used");
        else s.getOrCreateTag().putInt("used", used);
    }

    public static int percent(ItemStack s) {
        return (left(s) * 100 + SECONDS - 1) / SECONDS;
    }

    @Override
    public boolean isBarVisible(ItemStack s) {
        return used(s) > 0;
    }

    @Override
    public int getBarWidth(ItemStack s) {
        return Math.round(13f * left(s) / SECONDS);
    }

    @Override
    public int getBarColor(ItemStack s) {
        return left(s) * 5 < SECONDS ? 0xE04A3A : 0x4AA8E0;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand), coal = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!coal.is(ItemTags.COALS) || used(s) == 0) return InteractionResultHolder.pass(s);
        if (!level.isClientSide) {
            set(s, left(s) + REFILL);
            if (!p.getAbilities().instabuild) coal.shrink(1);
            level.playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.35f, 1.9f);
            p.displayClientMessage(Component.translatable("closelook.gas.left", percent(s)).withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("closelook.gas.left", percent(s)).withStyle(ChatFormatting.AQUA));
        tip.add(Component.translatable("item.closelook.gas_canister.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
