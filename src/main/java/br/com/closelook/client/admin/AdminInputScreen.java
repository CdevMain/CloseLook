package br.com.closelook.client.admin;

import br.com.closelook.client.screen.CloseLookUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Campo de texto (uma linha ou várias) para uma ação do painel da DM. */
public class AdminInputScreen extends Screen {
    private final Screen parent;
    private final boolean multiline;
    private final String initial;
    private final Consumer<String> onConfirm;
    private EditBox line;
    private MultiLineEditBox area;

    public AdminInputScreen(Screen parent, Component title, String initial, boolean multiline, Consumer<String> onConfirm) {
        super(title);
        this.parent = parent;
        this.initial = initial == null ? "" : initial;
        this.multiline = multiline;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        int w = Math.min(360, width - 20), x = (width - w) / 2;
        int h = multiline ? Math.min(180, height - 90) : 20;
        int y = (height - h) / 2;
        if (multiline) {
            String value = area != null ? area.getValue() : initial;
            area = new MultiLineEditBox(font, x, y, w, h, getTitle(), getTitle());
            area.setCharacterLimit(4000);
            area.setValue(value);
            addRenderableWidget(area);
            setInitialFocus(area);
        } else {
            String value = line != null ? line.getValue() : initial;
            line = new EditBox(font, x, y, w, 20, getTitle());
            line.setMaxLength(256);
            line.setValue(value);
            addRenderableWidget(line);
            setInitialFocus(line);
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> confirm()).bounds(x + w - 164, y + h + 8, 80, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + w - 80, y + h + 8, 80, 20).build());
    }

    private void confirm() {
        String v = multiline ? area.getValue() : line.getValue();
        Minecraft.getInstance().setScreen(parent);
        onConfirm.accept(v);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!multiline && (key == 257 || key == 335)) {
            confirm();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        int w = Math.min(360, width - 20), x = (width - w) / 2;
        int h = multiline ? Math.min(180, height - 90) : 20;
        g.drawString(font, getTitle(), x, (height - h) / 2 - 12, CloseLookUi.PAPER, false);
        super.render(g, mx, my, pt);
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
