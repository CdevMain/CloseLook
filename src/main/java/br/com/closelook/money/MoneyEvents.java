package br.com.closelook.money;

import br.com.closelook.CloseLook;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.world.Drink;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Dinheiro numa mão, o que se usa nele na outra: tesoura rasga, terra suja, sangue mancha, água lava, slime remenda e
 * linha prende o maço. Uma peça por vez; agachado, a pilha toda.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID)
public final class MoneyEvents {
    private MoneyEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUse(PlayerInteractEvent.RightClickItem e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !works(e.getItemStack(), e.getEntity().getOffhandItem())) return;
        if (!e.getLevel().isClientSide) work(e.getEntity());
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
    }

    private static boolean dirt(ItemStack s) {
        return s.is(Items.DIRT) || s.is(Items.MUD) || s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.GRAVEL);
    }

    private static boolean water(ItemStack s) {
        return s.is(Items.POTION) && PotionUtils.getPotion(s) == Potions.WATER && !Chemistry.isChemical(s);
    }

    private static boolean blood(ItemStack s) {
        return s.is(Items.RED_DYE) || Chemistry.kind(Drink.contents(s)) == Chemistry.Kind.BLOOD;
    }

    /** Este dinheiro e esta ferramenta fazem alguma coisa juntos? */
    public static boolean works(ItemStack money, ItemStack tool) {
        if (Money.cents(money) <= 0 || tool.isEmpty()) return false;
        boolean bill = Money.bill(money);
        if (tool.getItem() instanceof ShearsItem) return bill && !Money.has(money, Money.Mark.TORN);
        if (dirt(tool)) return !Money.has(money, Money.Mark.DIRTY);
        if (blood(tool)) return !Money.has(money, Money.Mark.BLOOD);
        if (water(tool)) return Money.has(money, Money.Mark.DIRTY) || Money.has(money, Money.Mark.BLOOD);
        if (tool.is(Items.SLIME_BALL)) return Money.has(money, Money.Mark.TORN);
        return tool.is(Items.STRING) && bill && money.getCount() > 1;
    }

    /** Faz o que dá com o que está nas duas mãos. */
    public static boolean work(Player p) {
        ItemStack money = p.getMainHandItem(), tool = p.getOffhandItem();
        if (!works(money, tool)) return false;
        boolean free = p.getAbilities().instabuild;
        SoundEvent sound = SoundEvents.BOOK_PAGE_TURN;
        ItemStack out = money.split(tool.is(Items.STRING) || p.isShiftKeyDown() ? money.getCount() : 1);
        if (tool.getItem() instanceof ShearsItem) {
            Money.mark(out, Money.Mark.TORN, "");
            Money.unmark(out, Money.Mark.TAPED);
            tool.hurtAndBreak(1, p, x -> x.broadcastBreakEvent(InteractionHand.OFF_HAND));
            sound = SoundEvents.SHEEP_SHEAR;
        } else if (dirt(tool)) Money.mark(out, Money.Mark.DIRTY, "");
        else if (blood(tool)) {
            Money.mark(out, Money.Mark.BLOOD, Chemistry.donor(Drink.contents(tool)));
            if (!free) {
                if (tool.is(Items.RED_DYE)) tool.shrink(1);
                else Drink.empty(tool);
            }
            sound = SoundEvents.HONEY_BLOCK_PLACE;
        } else if (water(tool)) {
            Money.unmark(out, Money.Mark.DIRTY);
            Money.unmark(out, Money.Mark.BLOOD);
            sound = SoundEvents.BOTTLE_EMPTY;
            if (!free) p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.GLASS_BOTTLE));
        } else if (tool.is(Items.SLIME_BALL)) {
            Money.unmark(out, Money.Mark.TORN);
            Money.mark(out, Money.Mark.TAPED, "");
            if (!free) tool.shrink(1);
            sound = SoundEvents.SLIME_BLOCK_PLACE;
        } else {
            out = BundleItem.of(out);
            if (!free) tool.shrink(1);
        }
        if (p.getMainHandItem().isEmpty()) p.setItemInHand(InteractionHand.MAIN_HAND, out);
        else if (!p.getInventory().add(out)) p.drop(out, false);
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.7f, 1.4f);
        return true;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        for (Money.Mark m : Money.Mark.values()) if (Money.has(e.getItemStack(), m))
            e.getToolTip().add(net.minecraft.network.chat.Component.translatable("closelook.money.mark." + m.name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(m == Money.Mark.BLOOD ? net.minecraft.ChatFormatting.DARK_RED : net.minecraft.ChatFormatting.GRAY));
    }
}
