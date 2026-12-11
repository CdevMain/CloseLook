package br.com.closelook.client.archive;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.core.FolderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Nome de uma pasta (criar ou renomear). Ao confirmar volta para a tela de origem e chama o callback. */
public class FolderNameScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> onDone;
    private String name;
    private Button ok;
    private int px, py, pw, ph;

    public FolderNameScreen(Screen parent, Component title, String initial, Consumer<String> onDone) {
        super(title);
        this.parent = parent;
        this.onDone = onDone;
        this.name = initial == null ? "" : initial;
    }

    @Override
    protected void init() {
        pw = Math.min(260, width - 20);
        ph = 96;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        EditBox box = new EditBox(font, px + 10, py + 44, pw - 20, 16, Component.translatable("closelook.folder.name"));
        box.setMaxLength(FolderManager.MAX_NAME);
        box.setValue(name);
        box.setResponder(s -> {
            name = s;
            if (ok != null) ok.active = !s.isBlank();
        });
        addRenderableWidget(box);
        setInitialFocus(box);
        ok = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.confirm"), b -> confirm())
                .bounds(px + pw - 190, py + ph - 26, 88, 20).build());
        ok.active = !name.isBlank();
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + pw - 98, py + ph - 26, 88, 20).build());
    }

    private void confirm() {
        if (name.isBlank()) return;
        Minecraft.getInstance().setScreen(parent);
        onDone.accept(name.trim());
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == 257 || key == 335) && !name.isBlank()) {
            confirm();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        g.drawString(font, Component.translatable("closelook.folder.name"), px + 10, py + 32, CloseLookUi.LABEL, false);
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
