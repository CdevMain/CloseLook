package br.com.closelook.client.audio;

import br.com.closelook.audio.Cassette;
import br.com.closelook.audio.CassetteTier;
import br.com.closelook.block.RecorderMode;
import br.com.closelook.menu.RecorderMenu;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SRecorderAction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Tela do gravador: fita, etiqueta escrita à mão, contador e botões. */
public class RecorderScreen extends AbstractContainerScreen<RecorderMenu> {
    private EditBox label;
    private Button save;
    private final Button[] controls = new Button[4];
    private ItemStack shownTape = ItemStack.EMPTY;

    public RecorderScreen(RecorderMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 186;
        inventoryLabelY = 93;
    }

    @Override
    protected void init() {
        super.init();
        label = new EditBox(font, leftPos + 8, topPos + 20, 120, 16, Component.translatable("closelook.recorder.label"));
        label.setMaxLength(Cassette.MAX_LABEL);
        label.setHint(Component.translatable("closelook.recorder.label_hint"));
        addRenderableWidget(label);
        save = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.recorder.save_label"),
                b -> NetworkHandler.sendToServer(new C2SRecorderAction(4, label.getValue()))).bounds(leftPos + 132, topPos + 19, 36, 18).build());
        String[] icons = {"\u23EA", "\u25B6", "\u25A0", "\u25CF"};
        String[] keys = {"rewind", "play", "stop", "record"};
        for (int i = 0; i < 4; i++) {
            final int a = i;
            controls[i] = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(icons[i]),
                            b -> NetworkHandler.sendToServer(new C2SRecorderAction(a, "")))
                    .bounds(leftPos + 8 + i * 26 + (i >= 2 ? 58 : 0), topPos + 66, 24, 18)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.recorder." + keys[i])))
                    .build());
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack t = menu.tapeStack();
        if (!ItemStack.isSameItemSameTags(t, shownTape)) {
            // Fita trocada: a caixa mostra a etiqueta da fita nova (sem apagar o que a pessoa está digitando).
            if (!label.isFocused()) label.setValue(Cassette.label(t));
            shownTape = t.copy();
        }
        boolean has = menu.hasTape();
        label.setEditable(has);
        save.active = has;
        for (Button b : controls) b.active = has;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2B30);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFF3C3C43);
        // janela da fita
        g.fill(x + 130, y + 40, x + 168, y + 64, 0xFF1A1A1E);
        g.fill(x + 140, y + 43, x + 158, y + 61, 0xFF55555E);
        g.fill(x + 141, y + 44, x + 157, y + 60, 0xFF26262B);
        for (var s : menu.slots) {
            if (s.index == 0) continue;
            g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, 0xFF55555E);
            g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xFF26262B);
        }
        // contador e barra
        int head = menu.get(RecorderMenu.D_HEAD) * 100, len = menu.get(RecorderMenu.D_LEN) * 100, cap = menu.get(RecorderMenu.D_CAP) * 100;
        int bx = x + 8, by = y + 88, bw = imageWidth - 16;
        g.fill(bx, by, bx + bw, by + 3, 0xFF1A1A1E);
        if (cap > 0) {
            g.fill(bx, by, bx + bw * Math.min(len, cap) / cap, by + 3, 0xFF6B6B78);
            int hx = bx + bw * Math.min(head, cap) / cap;
            g.fill(hx, by - 1, hx + 1, by + 4, 0xFFE8E8E8);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0xE0E0E0, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xB0B0B0, false);
        int head = menu.get(RecorderMenu.D_HEAD) * 100, len = menu.get(RecorderMenu.D_LEN) * 100, cap = menu.get(RecorderMenu.D_CAP) * 100;
        if (menu.hasTape()) {
            String time = CassetteTier.clock(head) + " / " + CassetteTier.clock(len) + " (" + CassetteTier.clock(cap) + ")";
            line(g, time, 42, 0xD8D8D8);
        } else line(g, Component.translatable("closelook.recorder.insert_tape").getString(), 42, 0x9A9AA6);
        boolean rewinding = menu.get(RecorderMenu.D_MODE) == 3;
        RecorderMode mode = RecorderMode.values()[Math.max(0, Math.min(2, menu.get(RecorderMenu.D_MODE)))];
        if (rewinding) g.drawString(font, Component.translatable("closelook.recorder.mode.rewinding"), 8, 54, 0xE0B040, false);
        if (!rewinding) {
            boolean blink = mode != RecorderMode.RECORDING || (System.currentTimeMillis() / 500) % 2 == 0;
            int c = mode == RecorderMode.RECORDING ? 0xFF4040 : mode == RecorderMode.PLAYING ? 0x50D070 : 0x9A9AA6;
            if (blink) g.drawString(font, Component.translatable("closelook.recorder.mode." + mode.getSerializedName()), 8, 54, c, false);
        }
    }

    /** Espaço do texto, até a janela da fita. */
    private static final int TEXT_W = 118;

    /** Uma linha ao lado da janela da fita; a que não couber encolhe em vez de passar por cima dela. */
    private void line(GuiGraphics g, String text, int y, int color) {
        float k = Math.min(1, TEXT_W / (float) Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(8, y + 4 * (1 - k), 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        // Digitando a etiqueta, a tecla do inventário não fecha a tela.
        if (label.isFocused() && key != 256) return label.keyPressed(key, scan, mods) || label.canConsumeInput() || super.keyPressed(key, scan, mods);
        return super.keyPressed(key, scan, mods);
    }
}
