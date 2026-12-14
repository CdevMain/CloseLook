package br.com.closelook.carry;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Caixa, bolsa ou maleta na mão. Fechada não se mexe no que há dentro: é preciso pôr no chão. A caixa com alguma coisa
 * ocupa as duas mãos: não dá para trocar de item, bater nem correr até deixá-la em algum lugar.
 */
public class CaseItem extends BlockItem {
    private static final UUID WEIGHT = UUID.fromString("1b6a6f0e-1a6e-4c0c-9d0e-6a3f1b7c2a11");
    public final Carry.Kind kind;

    public CaseItem(CaseBlock b, Properties props) {
        super(b, props);
        kind = b.kind;
    }

    public static boolean filled(ItemStack s) {
        CompoundTag t = BlockItem.getBlockEntityData(s);
        return t != null && !t.getList("Items", Tag.TAG_COMPOUND).isEmpty();
    }

    /** Está com uma caixa nas duas mãos? */
    public static boolean carrying(Player p) {
        return p.getMainHandItem().getItem() instanceof CaseItem c && c.kind == Carry.Kind.BOX;
    }

    /** E ela tem peso, prendendo a pessoa até ser deixada em algum lugar (no criativo não prende). */
    public static boolean burdened(Player p) {
        return carrying(p) && !p.getAbilities().instabuild && filled(p.getMainHandItem());
    }

    public static boolean box(ItemStack s) {
        return s.getItem() instanceof CaseItem c && c.kind == Carry.Kind.BOX;
    }

    /** A caixa pede as duas mãos: com algo na segunda, avisa e não deixa pegar. */
    public static boolean handsFree(Player p, ItemStack what) {
        if (!box(what) || p.getOffhandItem().isEmpty()) return true;
        p.displayClientMessage(Component.translatable("closelook.case.two_hands"), true);
        return false;
    }

    /**
     * A caixa nunca fica na segunda mão, e quem a segura não tem nada lá: o que estiver vai para o inventário (sem
     * espaço, cai no chão).
     */
    public static void clearOffhand(Player p) {
        ItemStack off = p.getOffhandItem();
        if (off.isEmpty()) return;
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (!p.getInventory().add(off) && !off.isEmpty()) p.drop(off, false);
    }

    /** Agachado, clicando no ar: dar um nome. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player p, net.minecraft.world.InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (!p.isShiftKeyDown() || hand != net.minecraft.world.InteractionHand.MAIN_HAND || !p.getAbilities().mayBuild) return super.use(level, p, hand);
        if (level.isClientSide) net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> br.com.closelook.client.carry.CaseNameScreen.open(s));
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    /** Nada de caixa dentro de caixa. */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public com.google.common.collect.Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack s) {
        if (slot != EquipmentSlot.MAINHAND || kind != Carry.Kind.BOX || !filled(s)) return super.getAttributeModifiers(slot, s);
        return com.google.common.collect.ImmutableMultimap.of(Attributes.MOVEMENT_SPEED,
                new AttributeModifier(WEIGHT, "Caixa cheia", -0.2, AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** Uma caixa cheia só existe na mão principal: se for parar em outro lugar do inventário, volta; se a mão já tem uma, cai no chão. */
    @Override
    public void inventoryTick(ItemStack s, Level level, Entity who, int slot, boolean selected) {
        if (kind != Carry.Kind.BOX || !(who instanceof Player p) || p.getAbilities().instabuild || !filled(s)) return;
        if (p.getMainHandItem() == s) {
            if (p.isSprinting()) p.setSprinting(false);
            return;
        }
        if (level.isClientSide || !p.isAlive()) return;
        Inventory inv = p.getInventory();
        int at = -1;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == s) at = i;
        if (at < 0) return;
        if (burdened(p)) {
            inv.setItem(at, ItemStack.EMPTY);
            p.drop(s, true);
            return;
        }
        ItemStack held = inv.getItem(inv.selected);
        inv.setItem(inv.selected, s);
        inv.setItem(at, ItemStack.EMPTY);
        if (!held.isEmpty() && !inv.add(held)) p.drop(held, false);
    }

    @Override
    public void onDestroyed(ItemEntity e) {
        CompoundTag t = BlockItem.getBlockEntityData(e.getItem());
        if (t == null) return;
        var items = net.minecraft.core.NonNullList.withSize(kind.slots, ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(t, items);
        net.minecraft.world.item.ItemUtils.onContainerDestroyed(e, items.stream().filter(s -> !s.isEmpty()));
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        if (filled(s)) out.add(Component.translatable("closelook.case.filled").withStyle(ChatFormatting.GOLD));
        out.add(Component.translatable("closelook.case.hint.name").withStyle(ChatFormatting.DARK_GRAY));
        out.add(Component.translatable("closelook.case.hint." + kind.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(br.com.closelook.client.carry.CarryPose.INSTANCE);
    }

    static void store(ItemStack s, BlockEntityType<?> type, CompoundTag t) {
        if (!t.isEmpty()) BlockItem.setBlockEntityData(s, type, t);
    }

    /** As que se tingem como couro. */
    public static class Dyed extends CaseItem implements DyeableLeatherItem {
        public Dyed(CaseBlock b, Properties props) {
            super(b, props);
        }

        @Override
        public int getColor(ItemStack s) {
            CompoundTag t = s.getTagElement(TAG_DISPLAY);
            return t != null && t.contains(TAG_COLOR, Tag.TAG_ANY_NUMERIC) ? t.getInt(TAG_COLOR) : kind == Carry.Kind.BAG ? 0x3C4A3A : Carry.LEATHER;
        }
    }
}
