package br.com.closelook.item;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Objetos de escritório e de mesa: porta-lápis de madeira (guarda lápis, caneta, marca-texto e marcadores), almofada de
 * carimbo (o carimbo descansa em cima) e porta-copos. O que está dentro viaja no item.
 */
public class DeskItem extends Item {
    public enum Kind {
        PENCIL_CUP("pencil_cup", 8), INK_PAD("ink_pad", 2), WOOD_COASTER("wood_coaster", 0), QUARTZ_COASTER("quartz_coaster", 0),
        STONE_COASTER("stone_coaster", 0);

        public final String id;
        public final int capacity;

        Kind(String id, int capacity) {
            this.id = id;
            this.capacity = capacity;
        }

        public boolean coaster() {
            return capacity == 0;
        }
    }

    private static final String CONTENTS = "closelook_tools";
    /** Espessura do porta-copos (em blocos): o copo sobe isso. */
    public static final double COASTER_HEIGHT = 0.5 / 16.0;

    public final Kind kind;

    public DeskItem(Kind kind, Properties props) {
        super(props);
        this.kind = kind;
    }

    public static boolean is(ItemStack s, Kind k) {
        return s.getItem() instanceof DeskItem d && d.kind == k;
    }

    public static boolean isCoaster(ItemStack s) {
        return s.getItem() instanceof DeskItem d && d.kind.coaster();
    }

    public static List<ItemStack> contents(ItemStack holder) {
        List<ItemStack> out = new ArrayList<>();
        if (!(holder.getItem() instanceof DeskItem) || holder.getTag() == null) return out;
        ListTag l = holder.getTag().getList(CONTENTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            ItemStack s = ItemStack.of(l.getCompound(i));
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    public static void setContents(ItemStack holder, List<ItemStack> in) {
        if (in.isEmpty()) {
            if (holder.getTag() != null) {
                holder.getTag().remove(CONTENTS);
                if (holder.getTag().isEmpty()) holder.setTag(null);
            }
            return;
        }
        ListTag l = new ListTag();
        for (ItemStack s : in) l.add(s.save(new CompoundTag()));
        holder.getOrCreateTag().put(CONTENTS, l);
    }

    /** O que cabe em cada um: ferramentas de escrita no porta-lápis, na almofada, um carimbo de cada tipo (o comum e o de assinatura). */
    public static boolean accepts(ItemStack holder, ItemStack s) {
        if (!(holder.getItem() instanceof DeskItem d) || s.isEmpty() || contents(holder).size() >= d.kind.capacity) return false;
        return switch (d.kind) {
            case PENCIL_CUP -> s.getItem() instanceof PencilItem || s.getItem() instanceof WritingToolItem;
            case INK_PAD -> s.getItem() instanceof StampItem && contents(holder).stream().noneMatch(x -> x.is(s.getItem()));
            default -> false;
        };
    }

    /** Clique no objeto que está na mesa. Devolve true se guardou ou tirou algo (e o objeto continua lá). */
    public static boolean interact(br.com.closelook.entity.PlacedCassetteEntity e, Player p, InteractionHand hand, ItemStack held, ItemStack here) {
        if (!(here.getItem() instanceof DeskItem d) || d.kind.coaster()) return false;
        if (accepts(here, held)) {
            List<ItemStack> in = contents(here);
            in.add(held.copyWithCount(1));
            ItemStack next = here.copy();
            setContents(next, in);
            e.setStack(next);
            if (!p.getAbilities().instabuild) held.shrink(1);
            e.playSound(d.kind == Kind.INK_PAD ? SoundEvents.SLIME_BLOCK_PLACE : SoundEvents.WOOD_PLACE, 0.4f, 1.6f);
            return true;
        }
        if (held.isEmpty() && !p.isShiftKeyDown()) {
            List<ItemStack> in = contents(here);
            if (in.isEmpty()) return false;
            ItemStack out = in.remove(in.size() - 1);
            ItemStack next = here.copy();
            setContents(next, in);
            e.setStack(next);
            p.setItemInHand(hand, out);
            e.playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.5f);
            return true;
        }
        return false;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return contents(stack).isEmpty() ? 16 : 1;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        for (ItemStack s : contents(stack)) tooltip.add(Component.literal("• ").append(s.getHoverName()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.closelook." + (kind.coaster() ? "coaster" : kind.id) + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
