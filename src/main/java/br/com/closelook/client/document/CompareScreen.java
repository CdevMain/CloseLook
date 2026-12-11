package br.com.closelook.client.document;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * Comparar com a lupa: a tela dividida ao meio, uma página de cada lado (cada lado com as próprias setas). A lente
 * funciona dos dois lados, para conferir carimbos e assinaturas.
 */
public class CompareScreen extends Screen {
    private final Screen parent;
    private final DocumentView left;
    private final DocContext leftCtx;
    private final UUID rightId;
    private final DocContext rightCtx;
    private int leftPage, rightPage;
    private boolean lens = true;

    public CompareScreen(Screen parent, DocumentView left, int leftPage, DocContext leftCtx, UUID rightId, DocContext rightCtx) {
        super(Component.translatable("closelook.compare.title"));
        this.parent = parent;
        this.left = left;
        this.leftPage = leftPage;
        this.leftCtx = leftCtx;
        this.rightId = rightId;
        this.rightCtx = rightCtx;
    }

    private DocumentView right() {
        return ClientDocuments.preview(rightId, 0, rightCtx);
    }

    @Override
    protected void init() {
        int half = width / 2;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("◀"), b -> leftPage = Math.max(0, leftPage - 1))
                .bounds(half / 2 - 30, height - 24, 20, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▶"), b -> leftPage = Math.min(left.pages().size() - 1, leftPage + 1))
                .bounds(half / 2 + 10, height - 24, 20, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("◀"), b -> rightPage = Math.max(0, rightPage - 1))
                .bounds(half + half / 2 - 30, height - 24, 20, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("▶"), b -> {
            DocumentView r = right();
            if (r != null) rightPage = Math.min(r.pages().size() - 1, rightPage + 1);
        }).bounds(half + half / 2 + 10, height - 24, 20, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.magnifier.toggle"), b -> lens = !lens)
                .bounds(6, 4, 70, 18).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(width - 76, 4, 70, 18).build());
    }

    private int[] rect(DocumentView v, int side) {
        int half = width / 2;
        int x0 = side * half + 8, x1 = (side + 1) * half - 8, y0 = 40, y1 = height - 30;
        float s = Math.min((x1 - x0) / (float) v.type().pageWidth(), (y1 - y0) / (float) v.type().pageHeight());
        int w = Math.round(v.type().pageWidth() * s), h = Math.round(v.type().pageHeight() * s);
        return new int[]{x0 + (x1 - x0 - w) / 2, y0 + (y1 - y0 - h) / 2, w, h};
    }

    private void drawPage(GuiGraphics g, DocumentView v, int page, DocContext ctx, int[] r) {
        float s = r[2] / (float) v.type().pageWidth();
        g.pose().pushPose();
        g.pose().translate(r[0], r[1], 0);
        g.pose().scale(s, s, 1);
        DocumentRenderer.drawPage(g, v.type(), v.pages().get(page), ctx);
        g.pose().popPose();
    }

    private void side(GuiGraphics g, DocumentView v, int page, DocContext ctx, int side, int mx, int my) {
        int[] r = rect(v, side);
        g.drawCenteredString(font, CloseLookUi.ellipsize(font, v.title(), width / 2 - 20), side * width / 2 + width / 4, 28, CloseLookUi.PAPER);
        if (v.pages().isEmpty()) return;
        int p = Math.min(page, v.pages().size() - 1);
        g.fill(r[0] + 3, r[1] + 3, r[0] + r[2] + 3, r[1] + r[3] + 3, 0x70000000);
        g.enableScissor(r[0], r[1], r[0] + r[2], r[1] + r[3]);
        drawPage(g, v, p, ctx, r);
        g.disableScissor();
        String n = (p + 1) + " / " + v.pages().size();
        g.drawCenteredString(font, n, side * width / 2 + width / 4, height - 19, CloseLookUi.LABEL);
        if (lens && mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3])
            Magnifier.lens(g, mx, my, r, () -> drawPage(g, v, p, ctx, r));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xF0141210);
        g.fill(width / 2, 24, width / 2 + 1, height - 6, 0xFF5A4A3A);
        g.drawCenteredString(font, title, width / 2, 8, CloseLookUi.PAPER);
        side(g, left, leftPage, leftCtx, 0, mx, my);
        DocumentView r = right();
        if (r == null) g.drawCenteredString(font, Component.translatable("closelook.compare.loading"), width * 3 / 4, height / 2, CloseLookUi.MUTED);
        else side(g, r, rightPage, rightCtx, 1, mx, my);
        boolean over = lens && my > 40 && my < height - 30;
        Magnifier.cursor(over);
        super.render(g, mx, my, pt);
    }

    @Override
    public void removed() {
        Magnifier.cursor(false);
        super.removed();
    }

    @Override
    public void onClose() {
        Magnifier.cursor(false);
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
