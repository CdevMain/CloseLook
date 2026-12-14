package br.com.closelook.money;

import br.com.closelook.lab.SyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** O que entrou (em centavos, dinheiro e fichas separados) e o que está pronto para sair. */
public class ExchangerBlockEntity extends SyncedBlockEntity {
    public static final int WAIT = 60;
    private static final int MAX_OUT = 64;
    private static final long MAX = 1_000_000_000_000L;
    private long money, chips;
    private int wait;
    private final List<ItemStack> out = new ArrayList<>();

    public ExchangerBlockEntity(BlockPos pos, BlockState state) {
        super(Cash.EXCHANGER_BE.get(), pos, state);
    }

    public long money() {
        return money;
    }

    public long chips() {
        return chips;
    }

    public boolean ready() {
        return !out.isEmpty();
    }

    public List<ItemStack> output() {
        return out;
    }

    private void play(SoundEvent s, float volume, float pitch) {
        if (level != null) level.playSound(null, worldPosition, s, SoundSource.BLOCKS, volume, pitch);
    }

    private static long worth(ItemStack s) {
        if (s.getItem() instanceof ChipItem c) return c.unit.cents() * s.getCount();
        if (Money.has(s, Money.Mark.TORN)) return 0;
        if (s.getItem() instanceof BundleItem) return worth(BundleItem.bills(s));
        return Money.cents(s) * s.getCount();
    }

    /** Aceita a pilha inteira ou nada. */
    public boolean insert(ItemStack s, boolean simulate) {
        long v = worth(s);
        if (v <= 0 || money + chips + v > MAX || out.size() >= MAX_OUT) return false;
        if (simulate) return true;
        if (s.getItem() instanceof ChipItem) chips += v;
        else money += v;
        wait = WAIT;
        play(SoundEvents.CHAIN_PLACE, 0.5f, 1.7f);
        changed();
        return true;
    }

    void tick() {
        if (level == null || money + chips == 0 || level.hasNeighborSignal(worldPosition)) return;
        if (wait > 0) {
            if (--wait % 12 == 6) play(SoundEvents.COMPARATOR_CLICK, 0.25f, 1.3f);
            if (wait > 0) return;
        }
        // sobra que não dá para trocar (falta a peça daquele valor) espera a próxima entrada
        if (out.size() < MAX_OUT && convert()) {
            play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5f, 0.8f);
            play(SoundEvents.CHAIN_BREAK, 0.7f, 1.5f);
        }
    }

    private boolean convert() {
        long[] left = new long[1];
        long m = money, c = chips;
        money = chips = 0;
        pay(Money.change(m, u -> true, left), true);
        long keep = left[0];
        pay(Money.change(c, u -> u.item() != null, left), false);
        money = keep;
        chips = left[0];
        if (money == m && chips == c) return false;
        changed();
        return true;
    }

    private void pay(java.util.Map<Money.Unit, Integer> change, boolean asChips) {
        change.forEach((u, n) -> {
            Item i = asChips ? Cash.CHIPS.get(u).get() : u.item();
            for (int k = n; k > 0; k -= 64) put(new ItemStack(i, Math.min(64, k)));
        });
    }

    private void put(ItemStack s) {
        for (ItemStack o : out) {
            if (!ItemStack.isSameItemSameTags(o, s)) continue;
            int n = Math.min(s.getCount(), o.getMaxStackSize() - o.getCount());
            o.grow(n);
            s.shrink(n);
            if (s.isEmpty()) return;
        }
        out.add(s);
    }

    /** Entrega o que está pronto. */
    boolean collect(Player p) {
        if (out.isEmpty()) return false;
        List<ItemStack> all = List.copyOf(out);
        out.clear();
        all.forEach(s -> give(p, s));
        play(SoundEvents.ITEM_PICKUP, 0.6f, 1.2f);
        changed();
        return true;
    }

    /** Quebrada: sai tudo, e o que ainda não foi trocado volta como entrou. */
    void dropAll() {
        long[] left = new long[1];
        pay(Money.change(money, u -> u.item() != null, left), false);
        pay(Money.change(chips, u -> true, left), true);
        money = chips = 0;
        out.forEach(this::drop);
        out.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.putLong("Money", money);
        t.putLong("Chips", chips);
        t.putInt("Wait", wait);
        ListTag l = new ListTag();
        for (ItemStack s : out) l.add(s.save(new CompoundTag()));
        t.put("Out", l);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        money = Math.max(0, t.getLong("Money"));
        chips = Math.max(0, t.getLong("Chips"));
        wait = t.getInt("Wait");
        out.clear();
        for (Tag x : t.getList("Out", Tag.TAG_COMPOUND)) {
            ItemStack s = ItemStack.of((CompoundTag) x);
            if (!s.isEmpty()) out.add(s);
        }
    }

    // ------------------------------------------------------------------ funis

    private final LazyOptional<IItemHandler> in = LazyOptional.of(() -> new IItemHandler() {
        @Override
        public int getSlots() {
            return 1;
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack s, boolean simulate) {
            return s.isEmpty() || insert(s, simulate) ? ItemStack.EMPTY : s;
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack s) {
            return worth(s) > 0;
        }
    });

    private final LazyOptional<IItemHandler> below = LazyOptional.of(() -> new IItemHandler() {
        @Override
        public int getSlots() {
            return Math.max(1, out.size());
        }

        @Nonnull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot < out.size() ? out.get(slot) : ItemStack.EMPTY;
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack s, boolean simulate) {
            return s;
        }

        @Nonnull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot >= out.size() || amount <= 0) return ItemStack.EMPTY;
            ItemStack s = out.get(slot);
            if (simulate) return s.copyWithCount(Math.min(amount, s.getCount()));
            ItemStack got = s.split(amount);
            if (s.isEmpty()) out.remove(slot);
            changed();
            return got;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack s) {
            return false;
        }
    });

    @Nonnull
    @Override
    public <T> LazyOptional<T> getCapability(@Nonnull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER && !isRemoved()) return (side == Direction.DOWN ? below : in).cast();
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        in.invalidate();
        below.invalidate();
    }
}
