package br.com.closelook.lab;

import br.com.closelook.core.LabService;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.SampleCollectorItem;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Suporte de tubos de ensaio: seis furos; o clique vale para o furo em que se mira. Viaja com os tubos dentro. */
public class TubeRackItem extends Item {
    public static final int HOLES = 6;
    private static final String TUBES = "closelook_tubes";

    public TubeRackItem(Properties props) {
        super(props);
    }

    /** Centro do furo, em 1/16, da esquerda para a direita. */
    public static float holeX(int i) {
        return 3.25f + i * 1.9f;
    }

    public static NonNullList<ItemStack> tubes(ItemStack rack) {
        NonNullList<ItemStack> out = NonNullList.withSize(HOLES, ItemStack.EMPTY);
        CompoundTag t = rack.getTagElement(TUBES);
        if (t != null) ContainerHelper.loadAllItems(t, out);
        return out;
    }

    private static void set(ItemStack rack, NonNullList<ItemStack> tubes) {
        if (tubes.stream().allMatch(ItemStack::isEmpty)) {
            rack.removeTagKey(TUBES);
            return;
        }
        rack.getOrCreateTag().put(TUBES, ContainerHelper.saveAllItems(new CompoundTag(), tubes));
    }

    /** Furo mais perto do clique ({@code x} em blocos, do meio do suporte), entre os que servem. */
    private static int hole(NonNullList<ItemStack> tubes, double x, boolean full) {
        int best = -1;
        double dist = 0;
        for (int i = 0; i < HOLES; i++) {
            if (tubes.get(i).isEmpty() == full) continue;
            double d = Math.abs((holeX(i) - 8) / 16 - x);
            if (best < 0 || d < dist) {
                best = i;
                dist = d;
            }
        }
        return best;
    }

    public static boolean interact(PlacedCassetteEntity e, Player p, InteractionHand hand, ItemStack held, ItemStack here) {
        if (!(here.getItem() instanceof TubeRackItem)) return false;
        NonNullList<ItemStack> tubes = tubes(here);
        double x = e.lastHitSide();
        ItemStack next = here.copy();
        if (held.getItem() instanceof LiquidVesselItem v && !v.vial) {
            int i = hole(tubes, x, false);
            if (i < 0) return true;
            tubes.set(i, held.split(1));
            e.playSound(SoundEvents.GLASS_PLACE, 0.35f, 1.8f);
        } else {
            int i = hole(tubes, x, true);
            if (i < 0) return false;
            ItemStack tube = tubes.get(i);
            if (held.isEmpty() && !p.isShiftKeyDown()) {
                p.setItemInHand(hand, tube);
                tubes.set(i, ItemStack.EMPTY);
                e.playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.6f);
            } else if (held.getItem() instanceof SampleCollectorItem && p instanceof ServerPlayer sp) {
                LabService.collect(sp, held, tube);
                return true;
            } else if (!DropperItem.touch(p, held, tube, e.position().add(0, 0.3, 0))) return TestStripItem.dip(p, held, tube);
        }
        set(next, tubes);
        e.setStack(next);
        return true;
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return s.getTagElement(TUBES) == null ? 16 : 1;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        for (ItemStack t : tubes(s)) if (!t.isEmpty())
            tooltip.add(Component.literal("• ").append(Drink.filled(t) ? Drink.drinkName(Drink.isCoffee(t), Drink.contents(t)) : t.getHoverName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.closelook.test_tube_rack.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
