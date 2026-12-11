package br.com.closelook.client.document;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.ImageStore;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Importação de imagem para fotografias e documentos: lista os PNG da pasta
 * &lt;minecraft&gt;/closelook_images, envia o escolhido ao servidor (que valida e guarda) e devolve
 * o hash para a tela que pediu.
 */
public class ImageImportScreen extends Screen implements BoardChild {
    public interface Callback {
        void picked(String hash, int width, int height);
    }

    private static final int CELL_W = 64, CELL_H = 68, THUMB = 52, LOADS_PER_FRAME = 2;
    /** Miniaturas carregadas da pasta (liberadas ao sair da tela). */
    private final java.util.Map<Path, Thumb> thumbs = new java.util.HashMap<>();

    private record Thumb(net.minecraft.resources.ResourceLocation id, net.minecraft.client.renderer.texture.DynamicTexture tex,
                         int w, int h) {
    }
    private final Screen parent;
    private final Callback callback;
    private final List<Path> files = new ArrayList<>();
    private Path folder;
    private String status;
    private boolean uploading;
    private int scroll;
    private int px, py, pw, ph, listY, listH;

    public ImageImportScreen(Screen parent, Callback callback) {
        super(Component.translatable("closelook.screen.image.title"));
        this.parent = parent;
        this.callback = callback;
    }

    @Override
    public BoardScreen board() {
        return SlotPickScreen.boardOf(parent);
    }

    private void scan() {
        releaseThumbs();
        files.clear();
        folder = Minecraft.getInstance().gameDirectory.toPath().resolve("closelook_images");
        try {
            Files.createDirectories(folder);
            try (Stream<Path> s = Files.list(folder)) {
                s.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".png")).sorted().forEach(files::add);
            }
        } catch (IOException e) {
            status = Component.translatable("closelook.image.io").getString();
        }
    }

    @Override
    protected void init() {
        if (folder == null) scan();
        pw = Math.min(420, width - 20);
        ph = Math.min(300, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listY = py + 44;
        listH = ph - 44 - 34;
        int bw = (pw - 28) / 3;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open_folder"),
                b -> Util.getPlatform().openFile(folder.toFile())).bounds(px + 10, py + ph - 26, bw, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.refresh"), b -> {
            scan();
            rebuildWidgets();
        }).bounds(px + 14 + bw, py + ph - 26, bw, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + 18 + 2 * bw, py + ph - 26, bw, 20).build());
    }

    private int columns() {
        return Math.max(1, (pw - 20) / CELL_W);
    }

    private int rows() {
        return (files.size() + columns() - 1) / columns();
    }

    /** Carrega a miniatura (poucas por quadro, para não travar com pastas grandes); null se falhou ou ainda não. */
    private Thumb thumb(Path f, int[] budget) {
        if (thumbs.containsKey(f)) return thumbs.get(f);
        if (budget[0] <= 0) return null;
        budget[0]--;
        Thumb t = null;
        try {
            if (Files.size(f) <= 8L * 1024 * 1024) {
                try (var in = Files.newInputStream(f)) {
                    var img = com.mojang.blaze3d.platform.NativeImage.read(in);
                    var tex = new net.minecraft.client.renderer.texture.DynamicTexture(img);
                    var id = Minecraft.getInstance().getTextureManager().register("closelook_thumb", tex);
                    t = new Thumb(id, tex, img.getWidth(), img.getHeight());
                }
            }
        } catch (IOException | RuntimeException e) {
            t = null;
        }
        thumbs.put(f, t);
        return t;
    }

    private void releaseThumbs() {
        for (Thumb t : thumbs.values()) if (t != null) Minecraft.getInstance().getTextureManager().release(t.id());
        thumbs.clear();
    }

    @Override
    public void removed() {
        releaseThumbs();
        super.removed();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable("closelook.screen.image.hint",
                ImageStore.MAX_DIMENSION, ImageStore.MAX_UPLOAD_BYTES / 1024).getString(), pw - 20), px + 10, py + 28, CloseLookUi.MUTED, false);
        g.enableScissor(px + 8, listY, px + pw - 8, listY + listH);
        if (files.isEmpty())
            g.drawWordWrap(font, Component.translatable("closelook.screen.image.empty"), px + 12, listY + 4, pw - 24, CloseLookUi.LABEL);
        int cols = columns(), gx = px + 10 + (pw - 20 - cols * CELL_W) / 2;
        int[] budget = {LOADS_PER_FRAME};
        for (int i = 0; i < files.size(); i++) {
            int x = gx + (i % cols) * CELL_W, y = listY + (i / cols) * CELL_H - scroll;
            if (y + CELL_H < listY || y > listY + listH) continue;
            Path f = files.get(i);
            boolean hover = !uploading && CloseLookUi.inside(mx, my, x, y, CELL_W - 4, CELL_H - 4) && my >= listY && my < listY + listH;
            CloseLookUi.paper(g, x, y, CELL_W - 4, CELL_H - 4, hover);
            Thumb t = thumb(f, budget);
            int bx = x + (CELL_W - 4 - THUMB) / 2, by = y + 3;
            if (t != null) {
                float k = Math.min(THUMB / (float) t.w(), THUMB / (float) t.h());
                int tw = Math.max(1, Math.round(t.w() * k)), th = Math.max(1, Math.round(t.h() * k));
                g.blit(t.id(), bx + (THUMB - tw) / 2, by + (THUMB - th) / 2, tw, th, 0, 0, t.w(), t.h(), t.w(), t.h());
            } else {
                g.fill(bx, by, bx + THUMB, by + THUMB, 0x305A5650);
                String s = thumbs.containsKey(f) ? "✕" : "…";
                g.drawString(font, s, bx + (THUMB - font.width(s)) / 2, by + THUMB / 2 - 4, CloseLookUi.INK_SOFT, false);
            }
            String name = f.getFileName().toString();
            name = name.substring(0, name.length() - 4);
            g.drawString(font, CloseLookUi.ellipsize(font, name, CELL_W - 8), x + 2, y + THUMB + 5, CloseLookUi.INK, false);
            if (hover) {
                String size;
                try {
                    size = (Files.size(f) / 1024) + " KB";
                } catch (IOException e) {
                    size = "?";
                }
                hoverTip = Component.literal(f.getFileName() + " · " + size + (t != null ? " · " + t.w() + "×" + t.h() : ""));
            }
        }
        g.disableScissor();
        if (status != null) g.drawString(font, CloseLookUi.ellipsize(font, status, pw - 20), px + 10, listY + listH + 2,
                uploading ? CloseLookUi.LABEL : 0xFFE07A5F, false);
        super.render(g, mx, my, pt);
        if (hoverTip != null) g.renderTooltip(font, hoverTip, mx, my);
        hoverTip = null;
    }

    private Component hoverTip;

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (uploading || !CloseLookUi.inside(mx, my, px + 8, listY, pw - 16, listH)) return false;
        int cols = columns(), gx = px + 10 + (pw - 20 - cols * CELL_W) / 2;
        int col = (int) ((mx - gx) / CELL_W), row = (int) ((my - listY + scroll) / CELL_H);
        if (mx < gx || col >= cols) return false;
        int i = row * cols + col;
        if (i < 0 || i >= files.size()) return false;
        try {
            byte[] data = Files.readAllBytes(files.get(i));
            if (data.length > ImageStore.MAX_UPLOAD_BYTES) {
                status = Component.translatable("closelook.image.too_large").getString();
                return true;
            }
            uploading = true;
            status = Component.translatable("closelook.image.uploading").getString();
            ClientImages.upload(data, r -> {
                uploading = false;
                if (r.ok()) {
                    Minecraft.getInstance().setScreen(parent);
                    callback.picked(r.hash(), r.width(), r.height());
                } else {
                    status = Component.translatable(r.errorKey()).getString();
                }
            });
        } catch (IOException e) {
            status = Component.translatable("closelook.image.io").getString();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, rows() * CELL_H - listH);
        scroll = (int) Math.max(0, Math.min(max, scroll - delta * 24));
        return true;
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
