package br.com.closelook.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Identidade visual das telas do Close Look: pasta de dossiê escura com fichas de papel creme
 * e destaque em vermelho de barbante de quadro investigativo.
 */
public final class CloseLookUi {
    public static final int BACKDROP = 0xC0101418;
    public static final int FOLDER = 0xFF2B2420;
    public static final int FOLDER_EDGE = 0xFF4A3B2E;
    public static final int FOLDER_TAB = 0xFF3A2F27;
    public static final int PAPER = 0xFFEDE4CF;
    public static final int PAPER_HOVER = 0xFFF7F0DE;
    public static final int PAPER_SHADOW = 0x60000000;
    public static final int INK = 0xFF2A2622;
    public static final int INK_SOFT = 0xFF6B6255;
    public static final int ACCENT = 0xFFB0322A;
    public static final int LABEL = 0xFFD9CBB0;
    public static final int MUTED = 0xFF9C8F7A;

    private static final SimpleDateFormat DATE = new SimpleDateFormat("dd/MM/yyyy HH:mm");

    private CloseLookUi() {
    }

    /**
     * Fundos editáveis em pixel art: textures/gui/folder.png — pasta em (0,0) 64x64 (faixa de cima de 24 px, bordas
     * de 4 px) e ficha de papel em (0,64) 64x32 (com o mouse em cima em (64,64); faixa vermelha de 3 px à esquerda).
     */
    public static final net.minecraft.resources.ResourceLocation FOLDER_TEXTURE = br.com.closelook.CloseLook.id("textures/gui/folder.png");

    public static void folder(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, PAPER_SHADOW);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitNineSliced(FOLDER_TEXTURE, x, y, w, h, 4, 24, 4, 4, 64, 64, 0, 0);
    }

    public static void paper(GuiGraphics g, int x, int y, int w, int h, boolean hover) {
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, PAPER_SHADOW);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitNineSliced(FOLDER_TEXTURE, x, y, w, h, 3, 2, 2, 2, 64, 32, hover ? 64 : 0, 64);
    }

    public static void section(GuiGraphics g, Font font, Component label, int x, int y, int w) {
        g.drawString(font, label, x, y, LABEL, false);
        g.fill(x, y + 10, x + w, y + 11, FOLDER_EDGE);
    }

    public static String date(long millis) {
        synchronized (DATE) {
            return DATE.format(new Date(millis));
        }
    }

    public static String ellipsize(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String dots = "...";
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(dots))) + dots;
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }
}
