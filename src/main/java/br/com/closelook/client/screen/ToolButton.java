package br.com.closelook.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Botão com ícone (um item ou um desenho de pixels) e, se couber, o nome. O escolhido fica claro com um traço vermelho
 * embaixo, em vez de parecer desativado; sem nome à vista, ele aparece na dica.
 */
public class ToolButton extends CloseLookButton {
    /** Desenhos 9x9: cada '#' é um pixel. */
    public enum Icon {
        LEFT("    ##   ", "   ##    ", "  ##     ", " ##      ", "##       ", " ##      ", "  ##     ", "   ##    ", "    ##   "),
        RIGHT("   ##    ", "    ##   ", "     ##  ", "      ## ", "       ##", "      ## ", "     ##  ", "    ##   ", "   ##    "),
        MINUS("         ", "         ", "         ", "         ", " ####### ", "         ", "         ", "         ", "         "),
        PLUS("         ", "    #    ", "    #    ", "    #    ", " ####### ", "    #    ", "    #    ", "    #    ", "         "),
        INDEX("         ", "# ###### ", "         ", "# ###### ", "         ", "# ###### ", "         ", "# ###### ", "         "),
        ZOOM(" ####    ", "#    #   ", "#  # #   ", "# ###  # ", "#  # #   ", "#    #   ", " ####    ", "     ##  ", "      ## "),
        PLAY("  #      ", "  ##     ", "  ###    ", "  ####   ", "  #####  ", "  ####   ", "  ###    ", "  ##     ", "  #      "),
        PAUSE("         ", " ##  ##  ", " ##  ##  ", " ##  ##  ", " ##  ##  ", " ##  ##  ", " ##  ##  ", " ##  ##  ", "         "),
        CAMERA("         ", "  ###    ", "#########", "###   ###", "## ### ##", "## ### ##", "###   ###", "#########", "         "),
        CHEMISTRY("  ##     ", " ####    ", " #### ## ", "  ## ####", "   # ####", "   ## ## ", " ####    ", " ####    ", "  ##     "),
        DNA(" #     # ", " ####### ", "  #   #  ", "   # #   ", "    #    ", "   # #   ", "  #   #  ", " ####### ", " #     # "),
        PENCIL("      ## ", "     ####", "    # ###", "   ### # ", "  #####  ", " #####   ", "#####    ", "####     ", "##       "),
        VIRUS("#   #   #", " #  #  # ", "  #####  ", "  ## ##  ", "####### #", "  ## ##  ", "  #####  ", " #  #  # ", "#   #   #");

        final String[] rows;

        Icon(String... rows) {
            this.rows = rows;
        }
    }

    private static final int ACCENT = 0xFFD0483C;
    @Nullable
    private final Icon icon;
    private final ItemStack item;
    private final boolean selected, labelled;

    private ToolButton(Component name, OnPress press, int x, int y, int w, int h, @Nullable Icon icon, ItemStack item, boolean selected, boolean labelled, Component tip) {
        super(new Button.Builder(name, press).bounds(x, y, w, h).tooltip(Tooltip.create(tip)));
        this.icon = icon;
        this.item = item;
        this.selected = selected;
        this.labelled = labelled;
    }

    public static ToolButton icon(Icon icon, Component name, boolean labelled, boolean selected, int x, int y, int w, int h, OnPress press) {
        return new ToolButton(name, press, x, y, w, h, icon, ItemStack.EMPTY, selected, labelled, name);
    }

    public static ToolButton item(ItemStack item, Component name, Component tip, boolean labelled, boolean selected, int x, int y, int w, int h, OnPress press) {
        return new ToolButton(name, press, x, y, w, h, null, item, selected, labelled, tip);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        int v = !active ? 40 : selected || isHoveredOrFocused() ? 20 : 0;
        g.blitNineSliced(TEXTURE, getX(), getY(), getWidth(), getHeight(), 3, 3, 200, 20, 0, v);
        if (selected) g.fill(getX() + 3, getY() + getHeight() - 3, getX() + getWidth() - 3, getY() + getHeight() - 1, ACCENT);
        int color = active ? selected ? 0xFFFFF3D6 : 0xFFEDE4CF : 0xFF8A7E6C;
        var font = Minecraft.getInstance().font;
        int side = icon != null ? 9 : 16, gap = 3, text = labelled ? font.width(getMessage()) : 0;
        if (labelled && side + gap + text > getWidth() - 6) text = getWidth() - 6 - side - gap;
        int x = getX() + (getWidth() - side - (labelled ? gap + text : 0)) / 2, y = getY() + (getHeight() - side) / 2 - (selected ? 1 : 0);
        if (icon != null) draw(g, icon, x, y, color);
        else g.renderItem(item, x, y);
        if (labelled) g.drawString(font, font.plainSubstrByWidth(getMessage().getString(), text), x + side + gap, getY() + (getHeight() - 8) / 2 - (selected ? 1 : 0),
                (color & 0xFFFFFF) | Mth.ceil(alpha * 255f) << 24, true);
    }

    public static void draw(GuiGraphics g, Icon icon, int x, int y, int color) {
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++) {
                int end = c;
                while (end < 9 && icon.rows[r].charAt(end) == '#') end++;
                if (end > c) {
                    g.fill(x + c, y + r + 1, x + end, y + r + 2, 0x60000000);
                    g.fill(x + c, y + r, x + end, y + r + 1, color);
                    c = end;
                }
            }
    }
}
