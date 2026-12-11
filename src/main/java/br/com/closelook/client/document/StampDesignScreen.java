package br.com.closelook.client.document;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.StampDesign;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SStampCreate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

/**
 * Desenho do carimbo numa grade de 24×24: botão esquerdo pinta, direito apaga. "Gerar carimbo" envia ao
 * servidor, que cria a identidade (pixels com tonalidade própria). Depois de gerado, o desenho não muda.
 */
public class StampDesignScreen extends Screen {
    private final InteractionHand hand;
    private final StampDesign.Shape shape;
    private final int gw, gh;
    private final byte[] pixels;
    private int color = StampDesign.INKS[0];
    private int cell, gx, gy;
    private int painting; // 0 nada, 1 pinta, 2 apaga

    public StampDesignScreen(InteractionHand hand, StampDesign.Shape shape) {
        super(Component.translatable(shape == StampDesign.Shape.SIGNATURE ? "closelook.screen.signature.title" : "closelook.screen.stamp.title"));
        this.hand = hand;
        this.shape = shape;
        this.gw = shape.w;
        this.gh = shape.h;
        this.pixels = new byte[shape.length()];
    }

    public static void open(InteractionHand hand, StampDesign.Shape shape) {
        Minecraft.getInstance().setScreen(new StampDesignScreen(hand, shape));
    }

    private int ink() {
        int n = 0;
        for (byte b : pixels) n += b;
        return n;
    }

    @Override
    protected void init() {
        cell = Math.max(3, Math.min(10, Math.min((width - 40) / gw, (height - 110) / gh)));
        gx = (width - cell * gw) / 2;
        gy = 36;
        int by = gy + cell * gh + 10;
        for (int i = 0; i < StampDesign.INKS.length; i++) {
            int c = StampDesign.INKS[i];
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(c == color ? "■" : "□").withStyle(s -> s.withColor(c)), b -> {
                color = c;
                rebuildWidgets();
            }).bounds(width / 2 - StampDesign.INKS.length * 11 + i * 22, by, 20, 20).build());
        }
        by += 26;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.stamp.clear"), b -> java.util.Arrays.fill(pixels, (byte) 0))
                .bounds(width / 2 - 154, by, 100, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.stamp.generate"), b -> generate())
                .bounds(width / 2 - 50, by, 100, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(width / 2 + 54, by, 100, 20).build());
    }

    private void generate() {
        if (ink() < StampDesign.MIN_INK) return;
        minecraft.setScreen(new ConfirmScreen(ok -> {
            if (ok) {
                NetworkHandler.sendToServer(new C2SStampCreate(hand, pixels.clone(), color));
                minecraft.setScreen(null);
            } else minecraft.setScreen(this);
        }, Component.translatable("closelook.stamp.confirm"), Component.translatable("closelook.stamp.confirm_detail")));
    }

    private int index(double mx, double my) {
        int x = (int) Math.floor((mx - gx) / cell), y = (int) Math.floor((my - gy) / cell);
        return x < 0 || y < 0 || x >= gw || y >= gh ? -1 : y * gw + x;
    }

    private void paint(double mx, double my) {
        int i = index(mx, my);
        if (i >= 0 && painting != 0) pixels[i] = (byte) (painting == 1 ? 1 : 0);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (index(mx, my) < 0) return false;
        painting = button == 1 ? 2 : 1;
        paint(mx, my);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        paint(mx, my);
        return painting != 0 || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        painting = 0;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        g.drawCenteredString(font, title, width / 2, 10, CloseLookUi.PAPER);
        g.drawCenteredString(font, Component.translatable("closelook.stamp.hint", StampDesign.MIN_INK), width / 2, 22, CloseLookUi.MUTED);
        g.fill(gx - 2, gy - 2, gx + cell * gw + 2, gy + cell * gh + 2, 0xFF5A4A3A);
        g.fill(gx, gy, gx + cell * gw, gy + cell * gh, 0xFFF3EBC8);
        for (int i = 0; i < pixels.length; i++) {
            int x = gx + (i % gw) * cell, y = gy + (i / gw) * cell;
            if (pixels[i] != 0) g.fill(x, y, x + cell, y + cell, 0xFF000000 | color);
            else if (((i % gw) + (i / gw)) % 2 == 0) g.fill(x, y, x + cell, y + cell, 0x10000000);
        }
        int hover = index(mx, my);
        if (hover >= 0) {
            int x = gx + (hover % gw) * cell, y = gy + (hover / gw) * cell;
            g.fill(x, y, x + cell, y + cell, 0x50FFFFFF);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
