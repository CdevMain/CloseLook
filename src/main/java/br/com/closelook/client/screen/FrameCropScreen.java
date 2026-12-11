package br.com.closelook.client.screen;

import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.world.PaperRender;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SFrameCrop;
import br.com.closelook.network.packets.C2SOpenWallSheet;
import br.com.closelook.network.packets.S2COpenFrameCrop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * Recorte da foto de uma moldura: um retângulo com a proporção da janela da moldura sobre a foto inteira.
 * Arrastar dentro move; arrastar um canto muda o tamanho (o canto oposto fica parado); a rodinha do mouse
 * aproxima e afasta. "Aplicar" grava o recorte na moldura (todos veem igual).
 */
public class FrameCropScreen extends Screen {
    private static final int HANDLE = 5;

    private final UUID frame, document;
    private final String image;
    /** Recorte em coordenadas 0..1 da imagem (u0, v0, u1, v1); nulo até a imagem carregar. */
    private float[] crop;
    private final float[] initial;
    /** Área onde a foto inteira é desenhada na tela. */
    private int ix, iy, iw, ih;
    /** 0 = nada, 1 = mover, 2..5 = canto (sup. esq., sup. dir., inf. esq., inf. dir.). */
    private int drag;
    private double grabU, grabV;

    public FrameCropScreen(UUID frame, UUID document, String image, float[] crop) {
        super(Component.translatable("closelook.frame.crop.title"));
        this.frame = frame;
        this.document = document;
        this.image = image;
        this.initial = crop;
    }

    public static void open(S2COpenFrameCrop p) {
        Minecraft.getInstance().setScreen(new FrameCropScreen(p.frame(), p.document(), p.image(), p.crop()));
    }

    private ClientImages.Entry entry() {
        return ClientImages.get(image, DocContext.world(frame, document));
    }

    @Override
    protected void init() {
        int bw = 90, gap = 6, total = bw * 4 + gap * 3, bx = (width - total) / 2, by = height - 28;
        addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.frame.crop.apply"), b -> apply())
                .bounds(bx, by, bw, 20).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.frame.crop.center"), b -> {
            if (ready()) crop = centered();
        }).bounds(bx + (bw + gap), by, bw, 20).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.frame.crop.view"), b -> {
            NetworkHandler.sendToServer(new C2SOpenWallSheet(frame, document));
        }).bounds(bx + (bw + gap) * 2, by, bw, 20).build());
        addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(bx + (bw + gap) * 3, by, bw, 20).build());
    }

    private boolean ready() {
        ClientImages.Entry e = entry();
        return e.state == ClientImages.State.READY && e.width > 0 && e.height > 0;
    }

    private float imageAspect() {
        ClientImages.Entry e = entry();
        return (float) e.width / e.height;
    }

    private float[] centered() {
        return PaperRender.centeredCrop(imageAspect(), PaperRender.photoAspect());
    }

    private void apply() {
        if (crop != null) NetworkHandler.sendToServer(new C2SFrameCrop(frame, document, crop.clone()));
        onClose();
    }

    /** Largura do recorte (em u) para uma altura (em v), mantendo a proporção da janela da moldura. */
    private float uSpan(float vSpan) {
        return vSpan * PaperRender.photoAspect() / imageAspect();
    }

    private void layout() {
        ClientImages.Entry e = entry();
        int maxW = width - 40, maxH = height - 70;
        float a = (float) e.width / e.height;
        iw = maxW;
        ih = Math.round(maxW / a);
        if (ih > maxH) {
            ih = maxH;
            iw = Math.round(maxH * a);
        }
        ix = (width - iw) / 2;
        iy = 26 + (maxH - ih) / 2;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        g.drawCenteredString(font, getTitle(), width / 2, 8, CloseLookUi.PAPER);
        ClientImages.Entry e = entry();
        if (e.state == ClientImages.State.READY && e.texture != null && e.width > 0) {
            if (crop == null) crop = initial != null ? initial.clone() : centered();
            layout();
            g.blit(e.texture, ix, iy, iw, ih, 0, 0, e.width, e.height, e.width, e.height);
            int x0 = ix + Math.round(crop[0] * iw), y0 = iy + Math.round(crop[1] * ih);
            int x1 = ix + Math.round(crop[2] * iw), y1 = iy + Math.round(crop[3] * ih);
            // escurece o que fica de fora da moldura
            int shade = 0xA0000000;
            g.fill(ix, iy, ix + iw, y0, shade);
            g.fill(ix, y1, ix + iw, iy + ih, shade);
            g.fill(ix, y0, x0, y1, shade);
            g.fill(x1, y0, ix + iw, y1, shade);
            // borda e cantos
            g.renderOutline(x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, 0xFFEDE4CF);
            for (int[] c : new int[][]{{x0, y0}, {x1, y0}, {x0, y1}, {x1, y1}})
                g.fill(c[0] - HANDLE / 2 - 1, c[1] - HANDLE / 2 - 1, c[0] + HANDLE / 2 + 2, c[1] + HANDLE / 2 + 2, CloseLookUi.ACCENT);
            g.drawCenteredString(font, Component.translatable("closelook.frame.crop.hint"), width / 2, height - 42, CloseLookUi.MUTED);
        } else {
            Component msg = Component.translatable(e.state == ClientImages.State.FAILED ? "closelook.frame.crop.failed" : "closelook.frame.crop.loading");
            g.drawCenteredString(font, msg, width / 2, height / 2, CloseLookUi.MUTED);
        }
        super.render(g, mx, my, pt);
    }

    private double toU(double mx) {
        return (mx - ix) / iw;
    }

    private double toV(double my) {
        return (my - iy) / ih;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || crop == null) return false;
        double[][] corners = {{crop[0], crop[1]}, {crop[2], crop[1]}, {crop[0], crop[3]}, {crop[2], crop[3]}};
        for (int i = 0; i < 4; i++) {
            double cx = ix + corners[i][0] * iw, cy = iy + corners[i][1] * ih;
            if (Math.abs(mx - cx) <= HANDLE + 1 && Math.abs(my - cy) <= HANDLE + 1) {
                drag = 2 + i;
                return true;
            }
        }
        double u = toU(mx), v = toV(my);
        if (u >= crop[0] && u <= crop[2] && v >= crop[1] && v <= crop[3]) {
            drag = 1;
            grabU = u - crop[0];
            grabV = v - crop[1];
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag == 0 || crop == null) return super.mouseDragged(mx, my, button, dx, dy);
        double u = toU(mx), v = toV(my);
        if (drag == 1) {
            float su = crop[2] - crop[0], sv = crop[3] - crop[1];
            float u0 = (float) Math.max(0, Math.min(1 - su, u - grabU)), v0 = (float) Math.max(0, Math.min(1 - sv, v - grabV));
            crop = new float[]{u0, v0, u0 + su, v0 + sv};
            return true;
        }
        // canto: o oposto fica parado; a altura vem do mouse e a largura segue a proporção
        int c = drag - 2;
        boolean left = c == 0 || c == 2, top = c == 0 || c == 1;
        float au = left ? crop[2] : crop[0], av = top ? crop[3] : crop[1];
        float vSpan = (float) Math.abs(v - av);
        float maxV = top ? av : 1 - av;
        float maxU = left ? au : 1 - au;
        vSpan = Math.min(vSpan, maxV);
        float uSpan = uSpan(vSpan);
        if (uSpan > maxU) {
            uSpan = maxU;
            vSpan = uSpan / uSpan(1f);
        }
        if (vSpan < 0.05f) return true;
        float u0 = left ? au - uSpan : au, v0 = top ? av - vSpan : av;
        crop = new float[]{u0, v0, u0 + uSpan, v0 + vSpan};
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        drag = 0;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (crop == null) return false;
        // aproxima/afasta mantendo o centro
        float cu = (crop[0] + crop[2]) / 2, cv = (crop[1] + crop[3]) / 2;
        float vSpan = (crop[3] - crop[1]) * (delta > 0 ? 0.9f : 1.1f);
        float maxV = Math.min(1f, 1f / uSpan(1f));
        vSpan = Math.max(0.05f, Math.min(maxV, vSpan));
        float uSpan = uSpan(vSpan);
        float u0 = Math.max(0, Math.min(1 - uSpan, cu - uSpan / 2)), v0 = Math.max(0, Math.min(1 - vSpan, cv - vSpan / 2));
        crop = new float[]{u0, v0, u0 + uSpan, v0 + vSpan};
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
