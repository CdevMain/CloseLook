package br.com.closelook.client.document;

import br.com.closelook.CloseLook;
import br.com.closelook.document.StampDesign;
import br.com.closelook.item.LetterItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Desenha a carta aberta (envelope com a aba levantada) ao lado do papel que saiu dela. */
public final class LetterArt {
    private static final ResourceLocation OPEN = CloseLook.id("textures/gui/letter_open.png");
    private static final ResourceLocation HEART = CloseLook.id("textures/gui/letter_open_heart.png");
    private static final ResourceLocation FIRE = CloseLook.id("textures/gui/letter_open_fire.png");
    private static final ResourceLocation BROKEN = CloseLook.id("textures/gui/letter_open_seal_broken.png");

    private LetterArt() {
    }

    private static void blit(GuiGraphics g, ResourceLocation tex, int x, int y, int size) {
        g.blit(tex, x, y, size, size, 0, 0, 96, 96, 96, 96);
    }

    public static void draw(GuiGraphics g, ItemStack letter, int x, int y, int size) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int c = LetterItem.color(letter);
        g.setColor(((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, 1f);
        blit(g, OPEN, x, y, size);
        g.setColor(1f, 1f, 1f, 1f);
        switch (LetterItem.style(letter)) {
            case HEART -> blit(g, HEART, x, y, size);
            case FIRE -> blit(g, FIRE, x, y, size);
            default -> {
            }
        }
        if (LetterItem.seal(letter) != LetterItem.Seal.NONE) blit(g, BROKEN, x, y, size);
        CompoundTag st = LetterItem.stamp(letter);
        if (st != null) {
            // O carimbo de verdade, com o desenho e a tinta guardados na carta.
            byte[] px = st.getByteArray("pixels");
            int w = StampDesign.widthOf(px), h = StampDesign.heightOf(px);
            if (px.length == w * h) {
                float box = size * 0.24f, k = box / Math.max(w, h);
                float sx = x + size * 0.92f - w * k, sy = y + size * 0.46f;
                int ink = 0xFF000000 | st.getInt("color");
                g.pose().pushPose();
                g.pose().translate(sx, sy, 0);
                g.pose().scale(k, k, 1);
                for (int j = 0; j < h; j++)
                    for (int i = 0; i < w; i++)
                        if (px[j * w + i] != 0) g.fill(i, j, i + 1, j + 1, ink);
                g.pose().popPose();
            }
        }
        RenderSystem.disableBlend();
    }
}
