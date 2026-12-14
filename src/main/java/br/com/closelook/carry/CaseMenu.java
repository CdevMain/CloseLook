package br.com.closelook.carry;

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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkHooks;

/** O conteúdo, no jeito de um baú. Uma pessoa por vez. */
public class CaseMenu extends AbstractContainerMenu {
    private final Container box;
    /** Espaço a mais no alto, para o nome e o botão da senha. */
    public static final int TOP = 4;
    public final BlockPos pos;
    public final boolean locks;

    private CaseMenu(int id, Inventory inv, Container box, BlockPos pos, boolean locks) {
        super(Carry.CASE_MENU.get(), id);
        this.box = box;
        this.pos = pos;
        this.locks = locks;
        box.startOpen(inv.player);
        int rows = box.getContainerSize() / 9;
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(box, c + r * 9, 8 + c * 18, 20 + TOP + r * 18) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return s.getItem().canFitInsideContainerItems();
                }
            });
        int y = 34 + TOP + rows * 18;
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 8 + c * 18, y + 58));
    }

    public int rows() {
        return box.getContainerSize() / 9;
    }

    public static CaseMenu client(int id, Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        return new CaseMenu(id, inv, new SimpleContainer(buf.readVarInt()), pos, buf.readBoolean());
    }

    public static void open(ServerPlayer p, CaseBlockEntity be) {
        if (be.viewers() > 0) {
            p.displayClientMessage(Component.translatable("closelook.case.busy"), true);
            return;
        }
        Component title = be.name().isEmpty() ? be.getBlockState().getBlock().getName() : Component.literal(be.name());
        NetworkHooks.openScreen(p, new SimpleMenuProvider((id, inv, pl) -> new CaseMenu(id, inv, be.container(), be.getBlockPos(), be.kind.locks), title), buf -> {
            buf.writeBlockPos(be.getBlockPos());
            buf.writeVarInt(be.kind.slots);
            buf.writeBoolean(be.kind.locks);
        });
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack s = slot.getItem(), copy = s.copy();
        int n = box.getContainerSize();
        if (index < n ? !moveItemStackTo(s, n, slots.size(), true) : !moveItemStackTo(s, 0, n, false)) return ItemStack.EMPTY;
        if (s.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) {
        return box.stillValid(p);
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        box.stopOpen(p);
    }
}
