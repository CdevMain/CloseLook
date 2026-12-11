package br.com.closelook.menu;

import br.com.closelook.audio.Cassette;
import br.com.closelook.block.TapeDeckBlockEntity;
import br.com.closelook.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;

/** Tela da copiadora: original à esquerda, virgem à direita, botão copiar/cancelar e progresso. */
public class TapeDeckMenu extends AbstractContainerMenu {
    public static final int D_COPYING = 0, D_PROGRESS = 1, D_TOTAL = 2;
    private final ContainerData data;
    @Nullable
    private final TapeDeckBlockEntity be;
    private final BlockPos pos;

    private TapeDeckMenu(int id, Inventory inv, Container slots, ContainerData data, BlockPos pos, @Nullable TapeDeckBlockEntity be) {
        super(ModMenus.TAPE_DECK.get(), id);
        this.data = data;
        this.be = be;
        this.pos = pos;
        for (int i = 0; i < 2; i++) {
            addSlot(new Slot(slots, i, i == 0 ? 44 : 116, 40) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return Cassette.is(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 104 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, 162));
        addDataSlots(data);
    }

    public static TapeDeckMenu client(int id, Inventory inv, FriendlyByteBuf buf) {
        return new TapeDeckMenu(id, inv, new SimpleContainer(2), new SimpleContainerData(3), buf.readBlockPos(), null);
    }

    public static void open(ServerPlayer p, TapeDeckBlockEntity be) {
        ContainerData d = new ContainerData() {
            @Override
            public int get(int i) {
                return switch (i) {
                    case D_COPYING -> be.copying() ? 1 : 0;
                    case D_PROGRESS -> be.progressMs() / 100;
                    case D_TOTAL -> be.totalMs() / 100;
                    default -> 0;
                };
            }

            @Override
            public void set(int i, int v) {
            }

            @Override
            public int getCount() {
                return 3;
            }
        };
        BlockPos pos = be.getBlockPos();
        NetworkHooks.openScreen(p, new SimpleMenuProvider((id, inv, pl) -> new TapeDeckMenu(id, inv, be.slots(), d, pos, be),
                Component.translatable("block.closelook.tape_deck")), buf -> buf.writeBlockPos(pos));
    }

    public int get(int i) {
        return data.get(i);
    }

    /** 0 copiar, 1 cancelar. */
    public void action(ServerPlayer p, int action) {
        if (be == null || be.isRemoved()) return;
        if (action == 0) be.start(p);
        else be.cancel(p);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 2) {
            if (!moveItemStackTo(stack, 2, slots.size(), true)) return ItemStack.EMPTY;
        } else if (Cassette.is(stack)) {
            if (!moveItemStackTo(stack, 0, 2, false)) return ItemStack.EMPTY;
        } else return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return (be == null || !be.isRemoved()) && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
    }
}
