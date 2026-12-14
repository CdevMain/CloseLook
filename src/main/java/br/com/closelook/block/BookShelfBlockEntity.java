package br.com.closelook.block;

import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Os livros da estante, um por lugar. */
public class BookShelfBlockEntity extends BlockEntity {
    private final NonNullList<ItemStack> books = NonNullList.withSize(BookShelfBlock.SLOTS, ItemStack.EMPTY);
    /** Só no cliente: quanto cada livro já saiu da fila (o da mira vem um pouco para a frente). */
    public final float[] pulled = new float[BookShelfBlock.SLOTS];
    public long pulledAt;

    public BookShelfBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BOOK_SHELF.get(), pos, state);
    }

    private ShelfLayout.Place[] layout;

    /** Onde cada livro está; refeito quando algum entra ou sai. */
    public ShelfLayout.Place[] layout() {
        if (layout == null) layout = ShelfLayout.of(this::book, worldPosition.asLong());
        return layout;
    }

    /** Onde este livro ficaria se entrasse no lugar. */
    public ShelfLayout.Place preview(int slot, ItemStack book) {
        return ShelfLayout.of(i -> i == slot ? book : book(i), worldPosition.asLong())[slot];
    }

    /**
     * O lugar sob a mira: para pegar, o livro que está ali (ou encostado); para guardar, o vazio mais perto. -1 se não há.
     */
    public int aimed(BlockState state, net.minecraft.world.phys.BlockHitResult hit, boolean putting) {
        double[] at = BookShelfBlock.point(state, worldPosition, hit);
        if (at == null) return -1;
        int n = BookShelfBlock.COLUMNS, row = (int) at[2], col = Math.max(0, Math.min(n - 1, (int) (at[0] / 2)));
        if (putting) return vacant(row * n + col);
        int best = -1;
        float miss = 1.2f;
        for (int i = row * n; i < row * n + n; i++) {
            ShelfLayout.Place p = layout()[i];
            if (p == null || p.miss(at[0], at[1]) >= miss) continue;
            best = i;
            miss = p.miss(at[0], at[1]);
        }
        return best;
    }

    /** O lugar vazio mais perto deste, ou -1 com a estante cheia. */
    private int vacant(int slot) {
        int best = -1;
        for (int i = 0; i < books.size(); i++)
            if (books.get(i).isEmpty() && (best < 0 || distance(i, slot) < distance(best, slot))) best = i;
        return best;
    }

    public ItemStack book(int slot) {
        return slot < 0 || slot >= books.size() ? ItemStack.EMPTY : books.get(slot);
    }

    /** Guarda uma cópia do livro no lugar mirado ou, se estiver ocupado, no vazio mais perto. */
    public boolean put(int slot, ItemStack book) {
        int best = vacant(slot);
        if (best < 0 || book.isEmpty()) return false;
        ItemStack in = book.copyWithCount(1);
        java.util.UUID id = br.com.closelook.item.RealBookItem.copyId(in);
        for (ItemStack other : books)
            if (id != null && id.equals(br.com.closelook.item.RealBookItem.copyId(other))) br.com.closelook.item.RealBookItem.separate(in, level);
        books.set(best, in);
        changed();
        return true;
    }

    private static int distance(int a, int b) {
        int c = BookShelfBlock.COLUMNS;
        return Math.abs(a % c - b % c) + (a / c == b / c ? 0 : c);
    }

    public ItemStack take(int slot) {
        ItemStack s = book(slot);
        if (s.isEmpty()) return s;
        books.set(slot, ItemStack.EMPTY);
        changed();
        return s;
    }

    /** Estantes antigas podem ter dois itens do mesmo exemplar: cada um fica com o seu. */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level == null || level.isClientSide) return;
        java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
        for (ItemStack s : books) {
            java.util.UUID id = br.com.closelook.item.RealBookItem.copyId(s);
            if (id != null && !seen.add(id)) br.com.closelook.item.RealBookItem.separate(s, level);
        }
    }

    void dropAll() {
        if (level != null) Containers.dropContents(level, worldPosition, books);
        books.clear();
    }

    private void changed() {
        layout = null;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        ContainerHelper.saveAllItems(t, books);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        books.clear();
        layout = null;
        ContainerHelper.loadAllItems(t, books);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
