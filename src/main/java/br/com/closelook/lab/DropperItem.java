package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Conta-gotas: vazio, puxa de um tubo, frasco ou copo; cheio, pinga numa lâmina (uma gota de cada vez) ou despeja tudo
 * noutro tubo, onde os dois reagem. O produto químico sai do tubo de origem; bebida comum não se gasta.
 */
public class DropperItem extends Item {
    public static final int DROPS = 4;
    private static final String LEFT = "closelook_drops";

    public DropperItem(Properties props) {
        super(props);
    }

    public static int drops(ItemStack s) {
        return !Drink.filled(s) || s.getTag() == null ? 0 : Math.max(1, s.getTag().getInt(LEFT));
    }

    public static void empty(ItemStack s) {
        s.setTag(null);
    }

    /** Gasta uma gota; na última, o conta-gotas fica vazio. */
    public static void useDrop(ItemStack s) {
        int n = drops(s) - 1;
        if (n <= 0) empty(s);
        else s.getOrCreateTag().putInt(LEFT, n);
    }

    /** Conta-gotas num recipiente (na mão, na mesa ou no suporte). Devolve se tratou o clique; {@code target} pode mudar. */
    public static boolean touch(Player p, ItemStack dropper, ItemStack target, Vec3 at) {
        if (!(dropper.getItem() instanceof DropperItem) || dropper.getCount() != 1) return false;
        boolean vessel = target.getItem() instanceof LiquidVesselItem;
        if (!vessel && !(target.getItem() instanceof DrinkwareItem)) return false;
        if (p.level().isClientSide) return true;
        if (!Drink.filled(dropper)) {
            if (!Drink.filled(target)) return true;
            boolean chemical = Chemistry.isChemical(Drink.contents(target));
            if (Drink.isCoffee(target)) Drink.fillCoffee(dropper);
            else Drink.fill(dropper, Drink.contents(target));
            dropper.getOrCreateTag().putInt(LEFT, DROPS);
            if (chemical && vessel && !p.getAbilities().instabuild) Drink.empty(target);
            sound(p, at, 1.8f);
            return true;
        }
        if (!vessel) return true;
        if (!Drink.filled(target)) {
            if (Drink.isCoffee(dropper)) Drink.fillCoffee(target);
            else Drink.fill(target, Drink.contents(dropper));
            empty(dropper);
            sound(p, at, 1.2f);
        } else if (Chemistry.isChemical(Drink.contents(target)) && Chemistry.isChemical(Drink.contents(dropper))) {
            if (LabWork.pour(p, dropper, target, at)) empty(dropper);
        } else p.displayClientMessage(Component.translatable("closelook.chem.mix.raw").withStyle(ChatFormatting.GRAY), true);
        return true;
    }

    private static void sound(Player p, Vec3 at, float pitch) {
        p.level().playSound(null, at.x, at.y, at.z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.PLAYERS, 1f, pitch);
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return Drink.filled(s) ? 1 : 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack self = p.getItemInHand(hand), other = p.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (other.isEmpty() && p.isShiftKeyDown() && Drink.filled(self)) {
            if (!level.isClientSide) empty(self);
            return InteractionResultHolder.sidedSuccess(self, level.isClientSide);
        }
        if (self.getCount() > 1 && Drink.filled(other) && !level.isClientSide) {
            // da pilha, enche um só
            ItemStack one = self.split(1);
            if (!touch(p, one, other, p.getEyePosition()) || !Drink.filled(one)) self.grow(1);
            else if (!p.getInventory().add(one)) p.drop(one, false);
            return InteractionResultHolder.consume(p.getItemInHand(hand));
        }
        return touch(p, self, other, p.getEyePosition()) ? InteractionResultHolder.sidedSuccess(self, level.isClientSide) : InteractionResultHolder.pass(self);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (Drink.filled(s)) {
            tooltip.add(Component.translatable("closelook.drink.with", Drink.drinkName(Drink.isCoffee(s), Drink.contents(s))).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("closelook.dropper.left", drops(s), DROPS).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable("item.closelook.dropper.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
