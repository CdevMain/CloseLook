package br.com.closelook.money;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Notas presas com uma cinta. Agachado + clique tira a cinta. */
public class BundleItem extends Item {
    private static final String BILLS = "Bills";

    public BundleItem(Properties props) {
        super(props);
    }

    public static ItemStack of(ItemStack bills) {
        ItemStack s = new ItemStack(Cash.BUNDLE.get());
        s.getOrCreateTag().put(BILLS, bills.save(new CompoundTag()));
        return s;
    }

    public static ItemStack bills(ItemStack s) {
        return s.getTag() == null ? ItemStack.EMPTY : ItemStack.of(s.getTag().getCompound(BILLS));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand), in = bills(s);
        if (!p.isShiftKeyDown() || in.isEmpty()) return InteractionResultHolder.pass(s);
        level.playSound(p, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.5f);
        return InteractionResultHolder.sidedSuccess(in, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack s) {
        ItemStack in = bills(s);
        return in.isEmpty() ? super.getName(s) : Component.translatable("closelook.money.bundle", in.getCount(), in.getHoverName());
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        ItemStack in = bills(s);
        long v = Money.cents(in) * in.getCount();
        if (v > 0) out.add(Component.translatable("closelook.money.total", Money.text(v)).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("closelook.money.bundle.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
