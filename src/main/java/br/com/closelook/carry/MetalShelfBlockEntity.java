package br.com.closelook.carry;

import br.com.closelook.lab.SyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** O que está em cada lugar da prateleira: uma pilha inteira de um item. */
public class MetalShelfBlockEntity extends SyncedBlockEntity {
    private final NonNullList<ItemStack> items = NonNullList.withSize(MetalShelfBlock.SLOTS, ItemStack.EMPTY);
    public int version;

    public MetalShelfBlockEntity(BlockPos pos, BlockState state) {
        super(Carry.SHELF_BE.get(), pos, state);
    }

    public ItemStack item(int slot) {
        return slot < 0 || slot >= items.size() ? ItemStack.EMPTY : items.get(slot);
    }

    /** O outro lugar da mesma coluna. */
    private static int partner(int slot) {
        int n = MetalShelfBlock.COLUMNS;
        return slot / n % 2 == 0 ? slot + n : slot - n;
    }

    /** Onde começa, acima da chapa, o que está neste lugar (em 1/16): em cima do que houver embaixo. */
    public float height(int slot) {
        if (slot / MetalShelfBlock.COLUMNS % 2 == 0) return 0;
        return item(partner(slot)).getItem() instanceof CaseItem c && c.kind.locks ? 1.7f : MetalShelfBlock.CELL;
    }

    /** O lugar na mira; se está vazio e o outro da coluna não, o outro. */
    public int aimed(BlockHitResult hit) {
        Vec3 v = hit.getLocation().subtract(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5);
        int low = MetalShelfBlock.columnAt(getBlockState(), v), top = low + MetalShelfBlock.COLUMNS;
        float floor = MetalShelfBlock.FLOOR[low / (MetalShelfBlock.COLUMNS * MetalShelfBlock.LEVELS)];
        int at = v.y * 16 - floor >= height(top) ? top : low;
        return item(at).isEmpty() && !item(partner(at)).isEmpty() ? partner(at) : at;
    }

    /** Guarda o que couber na coluna (junto do que é igual; senão embaixo, ou por cima) e devolve quantos entraram. */
    public int put(int slot, ItemStack s) {
        int low = Math.min(slot, partner(slot)), top = Math.max(slot, partner(slot));
        for (int i : new int[]{slot, partner(slot)}) {
            ItemStack here = item(i);
            int n = ItemStack.isSameItemSameTags(here, s) ? Math.min(s.getCount(), here.getMaxStackSize() - here.getCount()) : 0;
            if (n <= 0) continue;
            here.grow(n);
            changed();
            return n;
        }
        int free = item(low).isEmpty() ? low : item(top).isEmpty() ? top : -1;
        if (free < 0 || s.isEmpty()) return 0;
        items.set(free, s.copy());
        changed();
        return s.getCount();
    }

    public ItemStack take(int slot, int max) {
        ItemStack here = item(slot);
        if (here.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = here.split(max);
        if (here.isEmpty()) items.set(slot, ItemStack.EMPTY);
        settle();
        changed();
        return out;
    }

    /** Nada fica no ar: sem o de baixo, o de cima desce. */
    private void settle() {
        for (int i = 0; i < items.size(); i++) {
            if (i / MetalShelfBlock.COLUMNS % 2 != 0 || !items.get(i).isEmpty() || items.get(partner(i)).isEmpty()) continue;
            items.set(i, items.get(partner(i)));
            items.set(partner(i), ItemStack.EMPTY);
        }
    }

    void dropAll() {
        items.forEach(this::drop);
        items.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        ContainerHelper.saveAllItems(t, items);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        items.clear();
        ContainerHelper.loadAllItems(t, items);
        settle();
        version++;
    }

    /** O que há dentro de uma caixa ou maleta na prateleira não vai para os outros computadores. */
    @Override
    public CompoundTag getUpdateTag() {
        NonNullList<ItemStack> seen = NonNullList.withSize(items.size(), ItemStack.EMPTY);
        for (int i = 0; i < seen.size(); i++) {
            ItemStack s = items.get(i).copy();
            CompoundTag data = s.getItem() instanceof CaseItem ? net.minecraft.world.item.BlockItem.getBlockEntityData(s) : null;
            if (data != null) {
                data.remove("Items");
                data.remove("Code");
                data.remove("Vault");
            }
            seen.set(i, s);
        }
        CompoundTag t = new CompoundTag();
        ContainerHelper.saveAllItems(t, seen);
        return t;
    }
}
