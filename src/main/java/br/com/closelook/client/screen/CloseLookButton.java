package br.com.closelook.client.screen;

import br.com.closelook.CloseLook;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Botão das telas do Close Look com o fundo em pixel art editável: textures/gui/button.png
 * (normal em y 0, mouse em cima em y 20, desativado em y 40; 200x20 cada, borda de 3 px).
 */
public class CloseLookButton extends Button {
    public static final ResourceLocation TEXTURE = CloseLook.id("textures/gui/button.png");

    protected CloseLookButton(Button.Builder b) {
        super(b);
    }

    public static Button.Builder builder(Component message, OnPress onPress) {
        return new Builder(message, onPress);
    }

    private static final class Builder extends Button.Builder {
        Builder(Component message, OnPress onPress) {
            super(message, onPress);
        }

        @Override
        public Button build() {
            return build(CloseLookButton::new);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
        g.setColor(1f, 1f, 1f, alpha);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        int v = !active ? 40 : isHoveredOrFocused() ? 20 : 0;
        g.blitNineSliced(TEXTURE, getX(), getY(), getWidth(), getHeight(), 3, 3, 200, 20, 0, v);
        g.setColor(1f, 1f, 1f, 1f);
        int color = active ? 0xEDE4CF : 0x8A7E6C;
        renderString(g, Minecraft.getInstance().font, color | Mth.ceil(alpha * 255f) << 24);
    }
}
