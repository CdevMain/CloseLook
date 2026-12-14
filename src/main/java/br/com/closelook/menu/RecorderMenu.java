package br.com.closelook.menu;

import br.com.closelook.audio.Cassette;
import br.com.closelook.block.RecorderBlock;
import br.com.closelook.block.RecorderBlockEntity;
import br.com.closelook.block.RecorderMode;
import br.com.closelook.item.PortableRecorderItem;
import br.com.closelook.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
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

/**
 * Tela do gravador: o slot da fita, a etiqueta da fita, os botões e o contador. Colocado no chão, comanda
 * o bloco; na mão ou no slot do Curios, o aparelho que a pessoa leva ({@link br.com.closelook.audio.WornRecorder}).
 */
public class RecorderMenu extends AbstractContainerMenu {
    /** Dados sincronizados (em décimos de segundo, cabem no short do pacote): modo, cabeça, gravado, capacidade. */
    public static final int D_MODE = 0, D_HEAD = 1, D_LEN = 2, D_CAP = 3;
    private final Container tape;
    private final ContainerData data;
    @Nullable
    private final BlockPos pos;
    @Nullable
    private final InteractionHand hand;
    @Nullable
    private final RecorderBlockEntity be;

    private RecorderMenu(int id, Inventory inv, Container tape, ContainerData data, @Nullable BlockPos pos,
                         @Nullable InteractionHand hand, @Nullable RecorderBlockEntity be) {
        super(ModMenus.RECORDER.get(), id);
        this.tape = tape;
        this.data = data;
        this.pos = pos;
        this.hand = hand;
        this.be = be;
        addSlot(new Slot(tape, 0, 141, 44) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return Cassette.is(stack);
            }

            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 8 + c * 18, 104 + r * 18));
        for (int c = 0; c < 9; c++) {
            final int slot = c;
            addSlot(new Slot(inv, c, 8 + c * 18, 162) {
                @Override
                public boolean mayPickup(Player p) {
                    // O gravador que abriu a tela não sai da mão enquanto ela está aberta.
                    return !(hand == InteractionHand.MAIN_HAND && slot == inv.selected) && super.mayPickup(p);
                }
            });
        }
        addDataSlots(data);
    }

    /** Lado cliente. */
    public static RecorderMenu client(int id, Inventory inv, FriendlyByteBuf buf) {
        int where = buf.readByte();
        BlockPos pos = where == BLOCK ? buf.readBlockPos() : null;
        InteractionHand hand = where == HAND ? buf.readEnum(InteractionHand.class) : null;
        return new RecorderMenu(id, inv, new SimpleContainer(1), new SimpleContainerData(4), pos, hand, null);
    }

    private static final int BLOCK = 0, HAND = 1, WORN = 2;

    public boolean placed() {
        return pos != null;
    }

    @Nullable
    public BlockPos pos() {
        return pos;
    }

    public int get(int i) {
        return data.get(i);
    }

    public boolean hasTape() {
        return !tape.getItem(0).isEmpty();
    }

    public ItemStack tapeStack() {
        return tape.getItem(0);
    }

    @Nullable
    public RecorderBlockEntity blockEntity() {
        return be;
    }

    public static void openBlock(ServerPlayer p, RecorderBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        Container c = new BlockTape(be);
        ContainerData d = new ContainerData() {
            @Override
            public int get(int i) {
                return switch (i) {
                    case D_MODE -> be.rewinding() ? 3 : be.mode().ordinal();
                    case D_HEAD -> be.headMs() / 100;
                    case D_LEN -> Math.max(be.lengthMs(), be.mode() == RecorderMode.RECORDING ? be.headMs() : 0) / 100;
                    case D_CAP -> be.capacityMs() / 100;
                    default -> 0;
                };
            }

            @Override
            public void set(int i, int v) {
            }

            @Override
            public int getCount() {
                return 4;
            }
        };
        NetworkHooks.openScreen(p, new SimpleMenuProvider((id, inv, pl) -> new RecorderMenu(id, inv, c, d, pos, null, be),
                Component.translatable("item.closelook.portable_recorder")), buf -> {
            buf.writeByte(BLOCK);
            buf.writeBlockPos(pos);
        });
    }

    /** A tecla: abre o gravador que a pessoa leva, no slot ou na mochila. */
    public static void openWorn(ServerPlayer p) {
        if (br.com.closelook.audio.WornRecorder.of(p).isEmpty()) {
            p.displayClientMessage(Component.translatable("closelook.recorder.none"), true);
            return;
        }
        openItem(p, null);
    }

    public static void openItem(ServerPlayer p, @Nullable InteractionHand hand) {
        ItemTape c = new ItemTape(p, hand);
        ContainerData d = new ContainerData() {
            @Override
            public int get(int i) {
                ItemStack t = c.getItem(0);
                if (t.isEmpty()) return 0;
                var tier = Cassette.tier(t);
                int mode = br.com.closelook.audio.WornRecorder.state(p, c.recorder()), head = br.com.closelook.audio.WornRecorder.head(p, c.recorder());
                return switch (i) {
                    case D_MODE -> mode;
                    case D_HEAD -> head / 100;
                    case D_LEN -> Math.max(Cassette.length(t), mode == 1 ? head : 0) / 100;
                    case D_CAP -> tier == null ? 0 : tier.capacityMs / 100;
                    default -> 0;
                };
            }

            @Override
            public void set(int i, int v) {
            }

            @Override
            public int getCount() {
                return 4;
            }
        };
        NetworkHooks.openScreen(p, new SimpleMenuProvider((id, inv, pl) -> new RecorderMenu(id, inv, c, d, null, hand, null),
                Component.translatable("item.closelook.portable_recorder")), buf -> {
            buf.writeByte(hand == null ? WORN : HAND);
            if (hand != null) buf.writeEnum(hand);
        });
    }

    /** Ações dos botões da tela (servidor). */
    public void action(ServerPlayer p, int action, String label) {
        if (action == 4) {
            if (be != null) {
                be.setLabel(label); // sem trocar a fita (trocar pararia a gravação)
                return;
            }
            ItemStack t = tape.getItem(0);
            if (t.isEmpty()) return;
            Cassette.setLabel(t, label);
            // grava de volta no item, sem parar o que estiver rodando
            if (tape instanceof ItemTape worn) PortableRecorderItem.setTape(worn.recorder(), t);
            else tape.setItem(0, t);
            return;
        }
        if (tape instanceof ItemTape worn) {
            br.com.closelook.audio.WornRecorder.press(p, worn.recorder(), RecorderBlock.Button.values()[Math.max(0, Math.min(3, action))]);
            return;
        }
        if (be == null || be.isRemoved()) return;
        RecorderBlock.press(be, RecorderBlock.Button.values()[Math.max(0, Math.min(3, action))], p);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) return ItemStack.EMPTY;
        } else if (Cassette.is(stack)) {
            if (!moveItemStackTo(stack, 0, 1, false)) return ItemStack.EMPTY;
        } else return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        if (be != null) return !be.isRemoved() && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64;
        if (hand != null) return player.getItemInHand(hand).getItem() instanceof PortableRecorderItem;
        return tape.stillValid(player);
    }

    /** Fita do gravador colocado (troca sempre com ele parado). */
    private record BlockTape(RecorderBlockEntity be) implements Container {
        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return be.tape().isEmpty();
        }

        @Override
        public ItemStack getItem(int i) {
            return i == 0 ? be.tape() : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int i, int n) {
            return i == 0 && n > 0 ? be.eject() : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            return removeItem(i, 1);
        }

        @Override
        public void setItem(int i, ItemStack stack) {
            if (i == 0) be.setTapeDirect(stack);
        }

        @Override
        public void setChanged() {
            be.setChanged();
        }

        @Override
        public boolean stillValid(Player p) {
            return !be.isRemoved();
        }

        @Override
        public void clearContent() {
            be.eject();
        }
    }

    /** Fita guardada no item na mão (BlockEntityTag, para ir junto quando o gravador é colocado). */
    private static final class ItemTape implements Container {
        private final Player player;
        /** Nulo: o que a pessoa leva no slot ou na mochila. */
        @Nullable
        private final InteractionHand hand;

        ItemTape(Player player, @Nullable InteractionHand hand) {
            this.player = player;
            this.hand = hand;
        }

        private ItemStack recorder() {
            ItemStack s = hand != null ? player.getItemInHand(hand) : player instanceof ServerPlayer sp ? br.com.closelook.audio.WornRecorder.of(sp) : ItemStack.EMPTY;
            return s.getItem() instanceof PortableRecorderItem ? s : ItemStack.EMPTY;
        }

        @Override
        public int getContainerSize() {
            return 1;
        }

        @Override
        public boolean isEmpty() {
            return getItem(0).isEmpty();
        }

        @Override
        public ItemStack getItem(int i) {
            ItemStack r = recorder();
            return i == 0 && !r.isEmpty() ? PortableRecorderItem.tape(r) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int i, int n) {
            ItemStack t = getItem(i);
            if (t.isEmpty() || n <= 0) return t;
            t = halt();
            PortableRecorderItem.setTape(recorder(), ItemStack.EMPTY);
            return t;
        }

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            return removeItem(i, 1);
        }

        @Override
        public void setItem(int i, ItemStack stack) {
            ItemStack r = recorder();
            if (i != 0 || r.isEmpty()) return;
            halt();
            PortableRecorderItem.setTape(r, stack);
        }

        /** Mexer na fita para o aparelho, que antes guarda nela o que gravou. */
        private ItemStack halt() {
            ItemStack r = recorder();
            if (player instanceof ServerPlayer sp && br.com.closelook.audio.WornRecorder.state(sp, r) != 0) br.com.closelook.audio.WornRecorder.stop(sp);
            return PortableRecorderItem.tape(r);
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player p) {
            return !recorder().isEmpty();
        }

        @Override
        public void clearContent() {
            setItem(0, ItemStack.EMPTY);
        }
    }
}
