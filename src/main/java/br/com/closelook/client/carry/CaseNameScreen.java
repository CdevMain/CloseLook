package br.com.closelook.client.carry;

import br.com.closelook.carry.C2SCaseName;
import br.com.closelook.carry.CaseBlockEntity;
import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.NetworkHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Dar nome à caixa, bolsa ou maleta que está na mão. */
public class CaseNameScreen extends Screen {
    private static final int W = 220, H = 92;
    private final ItemStack item;
    private EditBox name;

    private CaseNameScreen(ItemStack item) {
        super(Component.translatable("closelook.case.name.title"));
        this.item = item;
    }

    public static void open(ItemStack item) {
        Minecraft.getInstance().setScreen(new CaseNameScreen(item));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        String typed = name != null ? name.getValue() : item.hasCustomHoverName() ? item.getHoverName().getString() : "";
        name = new EditBox(font, x + 34, y + 25, W - 44, 18, Component.translatable("closelook.case.name"));
        name.setMaxLength(CaseBlockEntity.MAX_NAME);
        name.setHint(item.getItem().getName(item).copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        name.setValue(typed);
        addRenderableWidget(name);
        setInitialFocus(name);
        addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.case.name.save"), b -> save()).bounds(x + 10, y + H - 26, (W - 24) / 2, 18).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + 14 + (W - 24) / 2, y + H - 26, (W - 24) / 2, 18).build());
    }

    private void save() {
        NetworkHandler.sendToServer(new C2SCaseName(null, name.getValue().strip()));
        onClose();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 257 || key == 335) {
            save();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        name.tick();
        if (!(minecraft.player.getMainHandItem().getItem() instanceof br.com.closelook.carry.CaseItem)) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x, y, x + W, y + H, CloseLookUi.FOLDER_EDGE);
        g.fill(x + 1, y + 1, x + W - 1, y + H - 1, CloseLookUi.FOLDER);
        g.drawString(font, title, x + 10, y + 9, CloseLookUi.PAPER, false);
        g.renderItem(item, x + 11, y + 26);
        g.drawString(font, Component.translatable("closelook.case.name.lines"), x + 10, y + 50, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
