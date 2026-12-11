package br.com.closelook.client.document;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntConsumer;
import java.util.function.Predicate;

/**
 * Escolha de um slot do inventário (ex.: documento a anexar ou a receber uma página). Só os itens
 * aceitos pelo filtro podem ser clicados; o servidor confere o item real nesse slot.
 */
public class SlotPickScreen extends Screen implements BoardChild {
    private static final int SLOT = 20;
    private final Screen parent;
    private final Component hint;
    private final Predicate<ItemStack> filter;
    private final IntConsumer onPick;
    private int px, py, pw, ph, gx, gy;

    public SlotPickScreen(Screen parent, Component title, Component hint, Predicate<ItemStack> filter, IntConsumer onPick) {
        super(title);
        this.parent = parent;
        this.hint = hint;
        this.filter = filter;
        this.onPick = onPick;
    }

    public static BoardScreen boardOf(Screen s) {
        if (s instanceof BoardScreen b) return b;
        if (s instanceof BoardChild c) return c.board();
        return null;
    }

    @Override
    public BoardScreen board() {
        return boardOf(parent);
    }

    private static int slotAt(int col, int row) {
        if (row < 3) return 9 + row * 9 + col;
        if (row == 3) return col;
        return col == 0 ? Inventory.SLOT_OFFHAND : -1;
    }

    private Inventory inventory() {
        return Minecraft.getInstance().player.getInventory();
    }

    @Override
    protected void init() {
        pw = 9 * SLOT + 24;
        ph = 5 * SLOT + 74;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        gx = px + 12;
        gy = py + 34;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + (pw - 90) / 2, py + ph - 28, 90, 20).build());
    }

    private int slotUnder(double mx, double my) {
        for (int row = 0; row < 5; row++)
            for (int col = 0; col < 9; col++) {
                int slot = slotAt(col, row);
                if (slot < 0) continue;
                int sx = gx + col * SLOT, sy = gy + 8 + row * SLOT + (row >= 3 ? 4 : 0);
                if (CloseLookUi.inside(mx, my, sx, sy, SLOT - 2, SLOT - 2)) return slot;
            }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        g.drawString(font, CloseLookUi.ellipsize(font, hint.getString(), pw - 24), px + 12, py + 25, CloseLookUi.MUTED, false);
        int under = slotUnder(mx, my);
        ItemStack hovered = ItemStack.EMPTY;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = slotAt(col, row);
                if (slot < 0) continue;
                int sx = gx + col * SLOT, sy = gy + 8 + row * SLOT + (row >= 3 ? 4 : 0);
                ItemStack stack = inventory().getItem(slot);
                boolean ok = !stack.isEmpty() && filter.test(stack);
                g.fill(sx, sy, sx + SLOT - 2, sy + SLOT - 2, ok && under == slot ? CloseLookUi.PAPER_HOVER : ok ? 0xFF7A6650 : 0xFF3E332A);
                if (!stack.isEmpty()) {
                    br.com.closelook.client.compat.ClientCompat.INSTANCE.renderIcon(g, stack, sx + 1, sy + 1);
                    g.renderItemDecorations(font, stack, sx + 1, sy + 1);
                    if (!ok) g.fill(sx, sy, sx + SLOT - 2, sy + SLOT - 2, 0xA02B2420);
                    if (under == slot) hovered = stack;
                }
            }
        }
        super.render(g, mx, my, pt);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int slot = slotUnder(mx, my);
        if (slot < 0) return false;
        ItemStack stack = inventory().getItem(slot);
        if (stack.isEmpty() || !filter.test(stack)) return false;
        Minecraft.getInstance().setScreen(parent);
        onPick.accept(slot);
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
