package br.com.closelook.client.audio;

import br.com.closelook.audio.CassetteTier;
import br.com.closelook.menu.TapeDeckMenu;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SRecorderAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Copiadora: original à esquerda, virgem do mesmo tipo à direita; a cópia leva o tempo real do áudio. */
public class TapeDeckScreen extends AbstractContainerScreen<TapeDeckMenu> {
    private Button copy;

    public TapeDeckScreen(TapeDeckMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 186;
        inventoryLabelY = 93;
    }

    @Override
    protected void init() {
        super.init();
        copy = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.deck.copy"),
                b -> NetworkHandler.sendToServer(new C2SRecorderAction(menu.get(TapeDeckMenu.D_COPYING) == 1 ? 1 : 0, "")))
                .bounds(leftPos + 58, topPos + 64, 60, 18).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        copy.setMessage(Component.translatable(menu.get(TapeDeckMenu.D_COPYING) == 1 ? "closelook.deck.cancel" : "closelook.deck.copy"));
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B30);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFF3C3C43);
        for (var s : menu.slots) {
            g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, 0xFF55555E);
            g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xFF26262B);
        }
        int p = menu.get(TapeDeckMenu.D_PROGRESS), t = menu.get(TapeDeckMenu.D_TOTAL);
        int bx = x + 64, by = y + 47, bw = 48;
        g.fill(bx, by, bx + bw, by + 3, 0xFF1A1A1E);
        if (t > 0 && menu.get(TapeDeckMenu.D_COPYING) == 1) g.fill(bx, by, bx + bw * Math.min(p, t) / t, by + 3, 0xFF50D070);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0xE0E0E0, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xB0B0B0, false);
        g.drawCenteredString(font, Component.translatable("closelook.deck.original"), 52, 28, 0xB0B0B0);
        g.drawCenteredString(font, Component.translatable("closelook.deck.blank"), 124, 28, 0xB0B0B0);
        int p = menu.get(TapeDeckMenu.D_PROGRESS) * 100, t = menu.get(TapeDeckMenu.D_TOTAL) * 100;
        if (t > 0) g.drawCenteredString(font, CassetteTier.clock(p) + " / " + CassetteTier.clock(t), 88, 54, 0xD8D8D8);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }
}
