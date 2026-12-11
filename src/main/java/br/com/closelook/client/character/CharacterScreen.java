package br.com.closelook.client.character;

import br.com.closelook.board.BoardRules;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterRules;
import br.com.closelook.character.CharacterStatus;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ContextMenu;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.document.ImageImportScreen;
import br.com.closelook.client.document.SlotPickScreen;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.CharacterView;
import br.com.closelook.network.packets.C2SCharacterOp;
import br.com.closelook.network.packets.C2SOpenDocument;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ficha de personagem: dados (foto, nome, idade, gênero, descrição, ocupação, ID, apelidos, última
 * localização, status, observações), relações com outros personagens e documentos/fotografias
 * vinculados. Edição só para quem o servidor permite; conflitos de edição são avisados.
 */
public class CharacterScreen extends Screen implements BoardChild {
    private enum Tab {DATA, RELATIONS, DOCUMENTS}

    private static final String[] LINES = {"name", "age", "gender", "occupation", "customId", "nicknames", "lastLocation"};
    private static final int[] LIMITS = {CharacterRules.MAX_NAME, CharacterRules.MAX_AGE, CharacterRules.MAX_GENDER,
            CharacterRules.MAX_OCCUPATION, CharacterRules.MAX_CUSTOM_ID, CharacterRules.MAX_NICKNAMES, CharacterRules.MAX_LOCATION};
    private static final int ROW = 14;
    private static CharacterScreen active;

    private final Screen parent;
    private CharacterView view;
    private CompoundTag draft;
    private int baseRevision;
    private boolean dirty, conflict;
    private Tab tab = Tab.DATA;
    private String label = "";
    private ContextMenu menu;
    private final Map<String, EditBox> boxes = new LinkedHashMap<>();
    private int px, py, pw, ph, listY;

    public CharacterScreen(CharacterView view, Screen parent) {
        super(Component.translatable("closelook.screen.character.title"));
        this.parent = parent;
        this.view = view;
        this.draft = view.fields().copy();
        this.baseRevision = view.revision();
        active = this;
    }

    public static CharacterScreen active(UUID id) {
        return active != null && active.view.id().equals(id) ? active : null;
    }

    public static void forget() {
        active = null;
    }

    @Override
    public BoardScreen board() {
        return SlotPickScreen.boardOf(parent);
    }

    /** Nova versão vinda do servidor. Sem edição pendente, recarrega; com edição, avisa o conflito. */
    public void update(CharacterView v) {
        boolean changedByOther = v.revision() != baseRevision;
        view = v;
        if (!dirty || !changedByOther) {
            draft = v.fields().copy();
            baseRevision = v.revision();
            dirty = false;
            conflict = false;
        } else {
            conflict = true;
        }
        if (minecraft != null) rebuildWidgets();
    }

    private boolean editable() {
        return view.canEdit();
    }

    private void send(C2SCharacterOp op) {
        NetworkHandler.sendToServer(op);
    }

    private void set(String key, String value) {
        if (!draft.getString(key).equals(value)) {
            draft.putString(key, value);
            dirty = true;
        }
    }

    @Override
    protected void init() {
        boxes.clear();
        pw = Math.min(420, width - 16);
        ph = Math.min(280, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int tx = px + 120;
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.character.tab." + t.name().toLowerCase()),
                    x -> {
                        tab = t;
                        menu = null;
                        rebuildWidgets();
                    }).bounds(tx + i * 92, py + 6, 90, 18).build());
            b.active = tab != t;
        }
        // Coluna da foto, tipo e status
        int lx = px + 10;
        boolean ed = editable();
        Button kind = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(CharacterKind.byName(draft.getString("kind")).translationKey()), b -> {
            CharacterKind[] all = CharacterKind.values();
            set("kind", all[(CharacterKind.byName(draft.getString("kind")).ordinal() + 1) % all.length].name());
            rebuildWidgets();
        }).bounds(lx, py + 134, 100, 18).build());
        kind.active = ed;
        Button status = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(CharacterStatus.byName(draft.getString("status")).translationKey()), b -> {
            CharacterStatus[] all = CharacterStatus.values();
            set("status", all[(CharacterStatus.byName(draft.getString("status")).ordinal() + 1) % all.length].name());
            rebuildWidgets();
        }).bounds(lx, py + 156, 100, 18).build());
        status.active = ed;
        if (ed) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.change_photo"),
                    b -> minecraft.setScreen(new ImageImportScreen(this, (hash, w, h) -> {
                        set("photo", hash);
                        rebuildWidgets();
                    }))).bounds(lx, py + 178, 100, 18).build());
            if (!draft.getString("photo").isEmpty())
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove_photo"), b -> {
                    set("photo", "");
                    rebuildWidgets();
                }).bounds(lx, py + 200, 100, 18).build());
        }
        int by = py + ph - 26;
        if (ed) {
            Button save = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(conflict ? "closelook.button.save_anyway" : "closelook.button.save"),
                    b -> save()).bounds(px + pw - 196, by, 90, 20).build());
            save.active = dirty;
            if (conflict)
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.reload"), b -> {
                    dirty = false;
                    update(view);
                }).bounds(px + pw - 292, by, 90, 20).build());
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(px + pw - 100, by, 90, 20).build());
        switch (tab) {
            case DATA -> initData(tx, ed);
            case RELATIONS -> initLinks(tx, ed, true);
            case DOCUMENTS -> initLinks(tx, ed, false);
        }
    }

    private void initData(int tx, boolean ed) {
        int colW = (px + pw - 10 - tx - 8) / 2;
        for (int i = 0; i < LINES.length; i++) {
            String key = LINES[i];
            int x = i == 0 ? tx : tx + ((i - 1) % 2) * (colW + 8);
            int y = i == 0 ? py + 42 : py + 76 + ((i - 1) / 2) * 30;
            int w = i == 0 ? colW * 2 + 8 : colW;
            EditBox box = new EditBox(font, x, y, w, 14, Component.translatable("closelook.character.field." + key.toLowerCase()));
            box.setMaxLength(LIMITS[i]);
            box.setValue(draft.getString(key));
            box.setResponder(s -> set(key, s));
            box.setEditable(ed);
            boxes.put(key, addRenderableWidget(box));
        }
        int y = py + 76 + 3 * 30 + 12;
        int h = py + ph - 34 - y;
        int colW2 = (px + pw - 10 - tx - 8) / 2;
        MultiLineEditBox desc = new MultiLineEditBox(font, tx, y, colW2, h, Component.empty(),
                Component.translatable("closelook.character.field.description"));
        desc.setCharacterLimit(CharacterRules.MAX_DESCRIPTION);
        desc.setValue(draft.getString("description"));
        desc.setValueListener(s -> set("description", s));
        desc.active = ed;
        addRenderableWidget(desc);
        MultiLineEditBox notes = new MultiLineEditBox(font, tx + colW2 + 8, y, colW2, h, Component.empty(),
                Component.translatable("closelook.character.field.notes"));
        notes.setCharacterLimit(CharacterRules.MAX_NOTES);
        notes.setValue(draft.getString("notes"));
        notes.setValueListener(s -> set("notes", s));
        notes.active = ed;
        addRenderableWidget(notes);
    }

    private void initLinks(int tx, boolean ed, boolean relations) {
        listY = py + 34;
        List<CharacterView.Link> links = relations ? view.relations() : view.documents();
        int w = px + pw - 10 - tx;
        for (int i = 0; i < links.size(); i++) {
            CharacterView.Link l = links.get(i);
            int y = listY + i * ROW;
            if (y + ROW > py + ph - 60) break;
            int bx = tx + w;
            if (ed) {
                bx -= 14;
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("×"), b -> send(C2SCharacterOp.byId(view.context(),
                        relations ? C2SCharacterOp.Op.REMOVE_RELATION : C2SCharacterOp.Op.UNLINK_DOCUMENT, l.id())))
                        .bounds(bx, y, 13, 12).build());
            }
            if (l.element() != null && board() != null) {
                bx -= 44;
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open"), b -> openLinked(l, relations))
                        .bounds(bx, y, 42, 12).build());
            }
            if (!relations && ed && DocumentType.PHOTO.name().equals(l.detail())) {
                bx -= 56;
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.use_as_photo"),
                        b -> send(C2SCharacterOp.byId(view.context(), C2SCharacterOp.Op.PHOTO_FROM_DOCUMENT, l.id())))
                        .bounds(bx, y, 54, 12).build());
            }
        }
        if (!ed) return;
        int y = py + ph - 52;
        if (relations) {
            EditBox lbl = new EditBox(font, tx, y, 110, 16, Component.translatable("closelook.character.field.relation"));
            lbl.setMaxLength(CharacterRules.MAX_LABEL);
            lbl.setValue(label);
            lbl.setHint(Component.translatable("closelook.character.field.relation"));
            lbl.setResponder(s -> label = s);
            addRenderableWidget(lbl);
        }
        int x = relations ? tx + 116 : tx;
        if (board() != null && view.context().kind() == DocContext.Kind.BOARD) {
            int bx = x;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.from_board"), b -> pickFromBoard(bx, y + 18, relations))
                    .bounds(x, y, 90, 18).build());
            x += 94;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.from_inventory"), b -> pickFromInventory(relations))
                .bounds(x, y, 100, 18).build());
    }

    private void pickFromBoard(int sx, int sy, boolean relations) {
        BoardScreen b = board();
        if (b == null) return;
        ContextMenu m = new ContextMenu();
        for (InvestigationElement e : b.elements()) {
            UUID ref = relations ? BoardRules.characterId(e) : BoardRules.documentId(e);
            if (ref == null || ref.equals(view.id())) continue;
            DocContext target = DocContext.board(b.investigationId(), e.id(), b.view().context());
            m.add(Component.literal(e.title().isEmpty() ? "?" : e.title()), () -> send(relations
                    ? C2SCharacterOp.addRelation(view.context(), target, label)
                    : C2SCharacterOp.linkDocument(view.context(), target)));
        }
        if (m.isEmpty()) {
            minecraft.gui.setOverlayMessage(Component.translatable("closelook.character.nothing_on_board"), false);
            return;
        }
        m.open(font, sx, sy, width, height);
        menu = m;
    }

    private void pickFromInventory(boolean relations) {
        String l = label;
        minecraft.setScreen(new SlotPickScreen(this, Component.translatable(relations ? "closelook.screen.pick_character.title"
                : "closelook.screen.pick_document.title"), Component.translatable("closelook.screen.pick.hint"),
                relations ? st -> CharacterSheetItem.sheetId(st) != null && !view.id().equals(CharacterSheetItem.sheetId(st))
                        : st -> DocumentItem.documentId(st) != null,
                slot -> send(relations ? C2SCharacterOp.addRelation(view.context(), DocContext.item(slot), l)
                        : C2SCharacterOp.linkDocument(view.context(), DocContext.item(slot)))));
    }

    private void openLinked(CharacterView.Link l, boolean relation) {
        BoardScreen b = board();
        if (b == null || l.element() == null) return;
        DocContext ctx = DocContext.board(b.investigationId(), l.element(), b.view().context());
        if (relation) send(C2SCharacterOp.simple(ctx, C2SCharacterOp.Op.OPEN));
        else NetworkHandler.sendToServer(new C2SOpenDocument(ctx, false));
    }

    private void save() {
        send(C2SCharacterOp.save(view.context(), conflict ? -1 : baseRevision, draft.copy()));
        dirty = false;
        conflict = false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        int lx = px + 10;
        // foto
        CloseLookUi.paper(g, lx, py + 8, 100, 120, false);
        String photo = draft.getString("photo");
        if (!photo.isEmpty()) {
            ClientImages.Entry img = ClientImages.get(photo, view.context());
            if (img.state == ClientImages.State.READY && img.texture != null) {
                float k = Math.min(92f / img.width, 112f / img.height);
                int w = Math.round(img.width * k), h = Math.round(img.height * k);
                RenderSystem.enableBlend();
                g.blit(img.texture, lx + 50 - w / 2, py + 68 - h / 2, w, h, 0, 0, img.width, img.height, img.width, img.height);
            } else {
                g.drawCenteredString(font, "…", lx + 50, py + 64, CloseLookUi.INK_SOFT);
            }
        } else {
            g.drawCenteredString(font, Component.translatable("closelook.character.no_photo"), lx + 50, py + 64, CloseLookUi.INK_SOFT);
        }
        g.fill(lx, py + 8, lx + 100, py + 11, 0xFF000000 | CharacterKind.byName(draft.getString("kind")).color());
        int infoY = py + (editable() ? (draft.getString("photo").isEmpty() ? 202 : 224) : 180);
        g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable("closelook.document.owner", view.ownerName()).getString(), 104),
                lx, infoY, CloseLookUi.MUTED, false);
        g.drawString(font, CloseLookUi.ellipsize(font, CloseLookUi.date(view.modifiedAt()), 104), lx, infoY + 10, CloseLookUi.MUTED, false);
        int tx = px + 120;
        if (tab == Tab.DATA) {
            int colW = (px + pw - 10 - tx - 8) / 2;
            for (int i = 0; i < LINES.length; i++) {
                int x = i == 0 ? tx : tx + ((i - 1) % 2) * (colW + 8);
                int y = i == 0 ? py + 32 : py + 66 + ((i - 1) / 2) * 30;
                g.drawString(font, Component.translatable("closelook.character.field." + LINES[i].toLowerCase()), x, y, CloseLookUi.LABEL, false);
            }
            int y = py + 76 + 3 * 30 + 2;
            g.drawString(font, Component.translatable("closelook.character.field.description"), tx, y, CloseLookUi.LABEL, false);
            g.drawString(font, Component.translatable("closelook.character.field.notes"), tx + colW + 8, y, CloseLookUi.LABEL, false);
        } else {
            boolean relations = tab == Tab.RELATIONS;
            List<CharacterView.Link> links = relations ? view.relations() : view.documents();
            int w = px + pw - 10 - tx;
            g.drawString(font, Component.translatable(relations ? "closelook.character.relations" : "closelook.character.documents",
                    links.size(), relations ? CharacterRules.MAX_RELATIONS : CharacterRules.MAX_DOCUMENTS), tx, py + 26, CloseLookUi.LABEL, false);
            if (links.isEmpty())
                g.drawString(font, Component.translatable("closelook.character.none"), tx, listY + 2, CloseLookUi.MUTED, false);
            for (int i = 0; i < links.size(); i++) {
                int y = listY + i * ROW;
                if (y + ROW > py + ph - 60) break;
                CharacterView.Link l = links.get(i);
                CloseLookUi.paper(g, tx, y, w, ROW - 2, false);
                String detail = relations ? l.detail() : Component.translatable(DocumentType.byName(l.detail()).translationKey()).getString();
                String text = l.title() + (detail.isEmpty() ? "" : " — " + detail) + (l.exists() ? "" : " ✕");
                g.drawString(font, CloseLookUi.ellipsize(font, text, w - 130), tx + 4, y + 2, l.exists() ? CloseLookUi.INK : CloseLookUi.INK_SOFT, false);
            }
        }
        if (conflict)
            g.drawString(font, Component.translatable("closelook.editor.conflict"), px + 10, py + ph - 20, 0xFFE07A5F, false);
        else if (!editable())
            g.drawString(font, Component.translatable("closelook.character.read_only"), px + 10, py + ph - 20, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
        if (menu != null) menu.render(g, font, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            ContextMenu m = menu;
            menu = null;
            m.click(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        if (dirty && editable()) {
            minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                if (yes) {
                    dirty = false;
                    onClose();
                } else minecraft.setScreen(this);
            }, Component.translatable("closelook.editor.discard"), Component.translatable("closelook.editor.discard_detail")));
            return;
        }
        active = null;
        send(C2SCharacterOp.simple(view.context(), C2SCharacterOp.Op.CLOSE));
        Minecraft.getInstance().setScreen(parent instanceof BoardScreen || parent instanceof BoardChild ? parent : null);
    }

    public void closeSilently() {
        active = null;
        Minecraft.getInstance().setScreen(parent instanceof BoardScreen ? parent : null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
