package br.com.closelook.client.carry;

import br.com.closelook.carry.C2SCaseName;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.carry.CaseMenu;
import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.NetworkHandler;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Dentro da caixa ou maleta. O nome se troca clicando nele. Nas que têm segredo, o botão troca a senha. */
public class CaseScreen extends AbstractContainerScreen<CaseMenu> {
    private EditBox name;
    private String saved = "";

    public CaseScreen(CaseMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 116 + CaseMenu.TOP + menu.rows() * 18;
        inventoryLabelY = 23 + CaseMenu.TOP + menu.rows() * 18;
    }

    @Override
    protected void init() {
        super.init();
        String typed = name != null ? name.getValue() : null;
        if (typed == null && minecraft.level.getBlockEntity(menu.pos) instanceof CaseBlockEntity be) typed = saved = be.name();
        name = new EditBox(font, leftPos + 12, topPos + 9, menu.locks ? 84 : 132, 10, Component.translatable("closelook.case.name"));
        name.setBordered(false);
        name.setMaxLength(CaseBlockEntity.MAX_NAME);
        name.setTextColor(CloseLookUi.PAPER);
        name.setValue(typed == null ? "" : typed);
        name.moveCursorToStart();
        name.setResponder(v -> hint());
        hint();
        name.setEditable(minecraft.player.getAbilities().mayBuild);
        addRenderableWidget(name);
        if (minecraft.player.getAbilities().mayBuild) addRenderableWidget(br.com.closelook.client.screen.ToolButton.icon(br.com.closelook.client.screen.ToolButton.Icon.PENCIL,
                Component.translatable("closelook.case.name.hint"), false, false, leftPos + 12 + name.getWidth() + 4, topPos + 5, 18, 16, b -> {
                    setFocused(name);
                    name.setFocused(true);
                    name.moveCursorToEnd();
                }));
        if (menu.locks) addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.case.code"), b -> {
            var pos = menu.pos;
            onClose();
            CodeScreen.open(pos, true);
        }).bounds(leftPos + imageWidth - 52, topPos + 5, 45, 16).build());
    }

    /** Sem nome, mostra o de fábrica. */
    private void hint() {
        name.setSuggestion(name.getValue().isEmpty() ? minecraft.level.getBlockState(menu.pos).getBlock().getName().getString() : null);
    }

    private void send() {
        String now = name.getValue().strip();
        if (now.equals(saved)) return;
        saved = now;
        NetworkHandler.sendToServer(new C2SCaseName(menu.pos, now));
    }

    @Override
    protected void containerTick() {
        name.tick();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (name.isFocused() && !name.isMouseOver(mx, my)) {
            name.setFocused(false);
            setFocused(null);
            send();
        }
        return super.mouseClicked(mx, my, button);
    }

    /** Escrevendo o nome, as letras não fecham a tela nem trocam itens. */
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!name.isFocused() || key == 256) return super.keyPressed(key, scan, mods);
        if (key == 257 || key == 335) {
            name.setFocused(false);
            setFocused(null);
            send();
        } else name.keyPressed(key, scan, mods);
        return true;
    }

    /** O nome vai antes do aviso de que a tela fechou. */
    @Override
    public void onClose() {
        send();
        super.onClose();
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, CloseLookUi.FOLDER_EDGE);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, CloseLookUi.FOLDER);
        // a etiqueta: um campo que se vê que é de escrever
        boolean on = name.isFocused() || name.isMouseOver(mx, my);
        g.fill(x + 7, y + 5, x + 14 + name.getWidth(), y + 21, on ? CloseLookUi.PAPER : CloseLookUi.MUTED);
        g.fill(x + 8, y + 6, x + 13 + name.getWidth(), y + 20, 0xFF1C1714);
        for (var s : menu.slots) {
            g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, CloseLookUi.FOLDER_EDGE);
            g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xFF1C1714);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, CloseLookUi.MUTED, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
        if (name.isMouseOver(mx, my) && !name.isFocused() && menu.getCarried().isEmpty())
            g.renderTooltip(font, font.split(Component.translatable("closelook.case.name.hint"), 170), mx, my);
    }
}
