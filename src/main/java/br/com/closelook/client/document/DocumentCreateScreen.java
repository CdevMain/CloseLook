package br.com.closelook.client.document;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentType;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SCreateDocument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Criação de documento: escolha do tipo e do título (fotografias também pedem a imagem). Usada pelo
 * papel em branco do inventário e pelo quadro ("Novo documento").
 */
public class DocumentCreateScreen extends Screen implements BoardChild {
    private final Screen parent;
    private final int slot;
    private final BoardScreen board;
    private final float bx, by;
    private DocumentType type = DocumentType.PRINTED_PAGE;
    private String name = "";
    private String image;
    private int px, py, pw, ph;

    private DocumentCreateScreen(Screen parent, int slot, BoardScreen board, float bx, float by) {
        super(Component.translatable("closelook.screen.create_document.title"));
        this.parent = parent;
        this.slot = slot;
        this.board = board;
        this.bx = bx;
        this.by = by;
    }

    /** A partir do papel em branco que está no slot informado. */
    public static DocumentCreateScreen forItem(int slot) {
        return new DocumentCreateScreen(null, slot, null, 0, 0);
    }

    /** Direto no quadro, na posição (x, y) do canvas. */
    public static DocumentCreateScreen forBoard(BoardScreen board, float x, float y) {
        return new DocumentCreateScreen(board, -1, board, x, y);
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    protected void init() {
        pw = Math.min(300, width - 20);
        ph = Math.min(236, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        DocumentType[] types = java.util.Arrays.stream(DocumentType.values()).filter(DocumentType::creatable).toArray(DocumentType[]::new);
        int bw = (pw - 26) / 2;
        for (int i = 0; i < types.length; i++) {
            DocumentType t = types[i];
            Button b = br.com.closelook.client.screen.CloseLookButton.builder(Component.literal((t == type ? "▶ " : "") + Component.translatable(t.translationKey()).getString()), x -> {
                type = t;
                if (t != DocumentType.PHOTO) image = null;
                rebuildWidgets();
            }).bounds(px + 10 + (i % 2) * (bw + 6), py + 30 + (i / 2) * 22, bw, 20).build();
            addRenderableWidget(b);
        }
        int y = py + 30 + ((types.length + 1) / 2) * 22 + 14;
        EditBox box = new EditBox(font, px + 10, y, pw - 20, 16, Component.translatable("closelook.field.title"));
        box.setMaxLength(DocumentRules.MAX_TITLE);
        box.setValue(name);
        box.setResponder(s -> name = s);
        addRenderableWidget(box);
        y += 22;
        if (type == DocumentType.PHOTO) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(image == null ? "closelook.button.choose_image"
                    : "closelook.button.change_image"), b -> minecraft.setScreen(new ImageImportScreen(this, (hash, w, h) -> {
                image = hash;
                rebuildWidgets();
            }))).bounds(px + 10, y, pw - 20, 20).build());
        }
        Button create = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.create"), b -> create())
                .bounds(px + pw - 190, py + ph - 28, 88, 20).build());
        create.active = type != DocumentType.PHOTO || image != null;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + pw - 98, py + ph - 28, 88, 20).build());
    }

    private void create() {
        String t = name.isBlank() ? Component.translatable(type.translationKey()).getString() : name;
        if (board != null) {
            NetworkHandler.sendToServer(C2SCreateDocument.onBoard(board.investigationId(), board.view().context(), bx, by, type, t, image));
            Minecraft.getInstance().setScreen(board);
        } else {
            NetworkHandler.sendToServer(C2SCreateDocument.fromItem(slot, type, t, image));
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        // logo acima do campo: conta só os tipos que têm botão
        int kinds = (int) java.util.Arrays.stream(DocumentType.values()).filter(DocumentType::creatable).count();
        int y = py + 30 + (kinds + 1) / 2 * 22 + 4;
        g.drawString(font, Component.translatable("closelook.field.title"), px + 10, y, CloseLookUi.LABEL, false);
        if (type == DocumentType.PHOTO && image == null)
            g.drawString(font, Component.translatable("closelook.screen.create_document.photo_hint"), px + 10, y + 58, CloseLookUi.MUTED, false);
        if (image != null) g.drawString(font, Component.translatable("closelook.screen.create_document.image_ready"), px + 10, y + 58,
                0xFF8FBF7F, false);
        super.render(g, mx, my, pt);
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
