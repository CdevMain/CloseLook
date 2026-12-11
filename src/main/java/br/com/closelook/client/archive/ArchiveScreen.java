package br.com.closelook.client.archive;

import br.com.closelook.client.document.SlotPickScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.item.ArchiveFolderItem;
import br.com.closelook.network.FolderContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.ArchiveView;
import br.com.closelook.network.packets.C2SArchiveOp;
import br.com.closelook.network.packets.C2SFolderOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Gavetas do Arquivo: lista as pastas guardadas. Pastas sem acesso aparecem trancadas, sem nome nem
 * conteúdo. Não há grade de slots: só pastas entram, e o conteúdo é visto dentro de cada pasta.
 */
public class ArchiveScreen extends Screen {
    private static final int ROW = 24;
    private static ArchiveScreen active;
    private ArchiveView view;
    private int px, py, pw, ph, scroll;

    public ArchiveScreen(ArchiveView view) {
        super(Component.translatable("closelook.screen.archive.title"));
        this.view = view;
        active = this;
    }

    public static ArchiveScreen active() {
        return active;
    }

    public static void forget() {
        active = null;
    }

    public ArchiveView view() {
        return view;
    }

    public void update(ArchiveView v) {
        view = v;
        rebuildWidgets();
    }

    private int visibleRows() {
        return Math.max(1, (ph - 80) / ROW);
    }

    @Override
    protected void init() {
        pw = Math.min(340, width - 20);
        ph = Math.min(260, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        scroll = Math.max(0, Math.min(scroll, view.folders().size() - visibleRows()));
        boolean room = view.folders().size() < view.max();
        Button create = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.new_folder"), b ->
                Minecraft.getInstance().setScreen(new FolderNameScreen(this, Component.translatable("closelook.screen.folder_name.create"), "",
                        name -> NetworkHandler.sendToServer(C2SArchiveOp.create(view.pos(), name)))))
                .bounds(px + 10, py + ph - 28, 100, 20).build());
        create.active = room && view.hasBlankFolder();
        if (!view.hasBlankFolder()) create.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.translatable("closelook.archive.need_blank")));
        Button insert = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.store_folder"), b ->
                Minecraft.getInstance().setScreen(new SlotPickScreen(this, Component.translatable("closelook.button.store_folder"),
                        Component.translatable("closelook.archive.pick_folder"), s -> ArchiveFolderItem.folderId(s) != null,
                        slot -> NetworkHandler.sendToServer(C2SArchiveOp.insert(view.pos(), slot)))))
                .bounds(px + 114, py + ph - 28, 110, 20).build());
        insert.active = room;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 78, py + ph - 28, 68, 20).build());

        int rows = visibleRows();
        for (int i = 0; i < rows && scroll + i < view.folders().size(); i++) {
            ArchiveView.Line l = view.folders().get(scroll + i);
            int y = py + 46 + i * ROW;
            if (l.canOpen()) {
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open"), b ->
                        NetworkHandler.sendToServer(C2SFolderOp.of(FolderContext.block(view.pos(), l.id()), C2SFolderOp.Op.OPEN)))
                        .bounds(px + pw - 128, y + 1, 56, 18).build());
            }
            if (l.canEdit()) {
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_out"), b ->
                        NetworkHandler.sendToServer(C2SArchiveOp.take(view.pos(), l.id())))
                        .bounds(px + pw - 68, y + 1, 56, 18).build());
            }
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, view.folders().size() - visibleRows());
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        String count = view.folders().size() + "/" + view.max();
        g.drawString(font, count, px + pw - 10 - font.width(count), py + 8, CloseLookUi.MUTED, false);
        CloseLookUi.section(g, font, Component.translatable("closelook.archive.folders"), px + 10, py + 30, pw - 20);
        if (view.folders().isEmpty())
            g.drawString(font, Component.translatable("closelook.archive.empty"), px + 12, py + 50, CloseLookUi.MUTED, false);
        int rows = visibleRows();
        for (int i = 0; i < rows && scroll + i < view.folders().size(); i++) {
            ArchiveView.Line l = view.folders().get(scroll + i);
            int y = py + 46 + i * ROW;
            int w = pw - 20;
            CloseLookUi.paper(g, px + 10, y, w, ROW - 4, false);
            int textW = w - 140;
            if (l.canOpen()) {
                g.drawString(font, CloseLookUi.ellipsize(font, l.name(), textW), px + 16, y + 2, CloseLookUi.INK, false);
                String meta = Component.translatable("closelook.archive.folder_meta", l.count(), l.owner()).getString();
                g.drawString(font, CloseLookUi.ellipsize(font, meta, textW), px + 16, y + 11, CloseLookUi.INK_SOFT, false);
            } else {
                g.drawString(font, Component.translatable("closelook.archive.private_folder"), px + 16, y + 6, CloseLookUi.INK_SOFT, false);
            }
        }
        if (view.folders().size() > rows) {
            String s = (scroll + 1) + "-" + Math.min(view.folders().size(), scroll + rows) + " / " + view.folders().size();
            g.drawString(font, s, px + pw - 10 - font.width(s), py + 32, CloseLookUi.MUTED, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        active = null;
        NetworkHandler.sendToServer(C2SArchiveOp.of(view.pos(), C2SArchiveOp.Op.CLOSE));
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
