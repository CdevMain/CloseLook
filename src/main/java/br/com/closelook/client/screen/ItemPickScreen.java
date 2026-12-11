package br.com.closelook.client.screen;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.network.packets.C2SBoardOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Escolha de um item ou bloco do inventário para adicionar ao quadro. O cliente envia só o
 * slot; o servidor lê o item do inventário real do jogador. O item não é consumido.
 */
public class ItemPickScreen extends Screen implements InvestigationScreen, BoardChild {
    private static final int SLOT = 20;
    private final BoardScreen board;
    private final float x, y;
    private int px, py, pw, ph, gx, gy;

    public ItemPickScreen(BoardScreen board, float x, float y) {
        super(Component.translatable("closelook.screen.item_pick.title"));
        this.board = board;
        this.x = x;
        this.y = y;
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    public UUID investigationId() {
        return board.investigationId();
    }

    /** Slot do inventário na posição (coluna, linha) da grade: linhas 0-2 inventário, 3 barra rápida, 4 mão secundária. */
    private static int slotAt(int col, int row) {
        if (row < 3) return 9 + row * 9 + col;
        if (row == 3) return col;
        return col == 0 ? Inventory.SLOT_OFFHAND : -1;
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

    private Inventory inventory() {
        return Minecraft.getInstance().player.getInventory();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        g.drawString(font, Component.translatable("closelook.screen.item_pick.hint"), px + 12, py + 25, CloseLookUi.MUTED, false);
        ItemStack hovered = ItemStack.EMPTY;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = slotAt(col, row);
                if (slot < 0) continue;
                int sx = gx + col * SLOT, sy = gy + 8 + row * SLOT + (row >= 3 ? 4 : 0);
                ItemStack stack = inventory().getItem(slot);
                boolean hover = CloseLookUi.inside(mx, my, sx, sy, SLOT - 2, SLOT - 2);
                g.fill(sx, sy, sx + SLOT - 2, sy + SLOT - 2, hover && !stack.isEmpty() ? CloseLookUi.PAPER_HOVER : 0xFF5A4A3C);
                if (!stack.isEmpty()) {
                    br.com.closelook.client.compat.ClientCompat.INSTANCE.renderIcon(g, stack, sx + 1, sy + 1);
                    g.renderItemDecorations(font, stack, sx + 1, sy + 1);
                    if (hover) hovered = stack;
                }
            }
        }
        super.render(g, mx, my, pt);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = slotAt(col, row);
                if (slot < 0) continue;
                int sx = gx + col * SLOT, sy = gy + 8 + row * SLOT + (row >= 3 ? 4 : 0);
                if (!CloseLookUi.inside(mx, my, sx, sy, SLOT - 2, SLOT - 2) || inventory().getItem(slot).isEmpty()) continue;
                board.send(C2SBoardOp.addItem(board.investigationId(), board.view().context(), x, y, slot));
                onClose();
                return true;
            }
        }
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(board);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
