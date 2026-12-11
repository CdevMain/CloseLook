package br.com.closelook.client.screen;

import br.com.closelook.board.BoardRules;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ColorSwatches;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.network.packets.C2SBoardOp;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** Criação e edição de uma linha de relação: cor, tipo, rótulo e descrição; também remove a linha. */
public class RelationEditScreen extends Screen implements InvestigationScreen, BoardChild {
    private final BoardScreen board;
    private final UUID relationId;
    private final UUID from, to;
    private String type, label, description;
    private int color;
    private ColorSwatches swatches;
    private int px, py, pw, ph;

    private RelationEditScreen(BoardScreen board, InvestigationRelation r, UUID from, UUID to) {
        super(Component.translatable(r == null ? "closelook.screen.relation.new" : "closelook.screen.relation.title"));
        this.board = board;
        this.relationId = r == null ? null : r.id();
        this.from = r == null ? from : r.from();
        this.to = r == null ? to : r.to();
        this.type = r == null ? "" : r.relationType();
        this.label = r == null ? "" : r.label();
        this.description = r == null ? "" : r.description();
        this.color = r == null ? BoardRules.DEFAULT_RELATION_COLOR : r.color();
    }

    public static RelationEditScreen create(BoardScreen board, UUID from, UUID to) {
        return new RelationEditScreen(board, null, from, to);
    }

    public static RelationEditScreen edit(BoardScreen board, InvestigationRelation r) {
        return new RelationEditScreen(board, r, null, null);
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    public UUID investigationId() {
        return board.investigationId();
    }

    private boolean editable() {
        return board.can(InvestigationPermission.CREATE_RELATIONS);
    }

    private String titleOf(UUID id) {
        InvestigationElement e = board.model().elements.get(id);
        return e == null ? "?" : e.title().isEmpty() ? Component.translatable(e.type().translationKey()).getString() : e.title();
    }

    @Override
    public void tick() {
        boolean gone = !board.model().elements.containsKey(from) || !board.model().elements.containsKey(to)
                || (relationId != null && !board.model().relations.containsKey(relationId));
        if (gone) Minecraft.getInstance().setScreen(board);
    }

    @Override
    protected void init() {
        pw = Math.min(340, width - 20);
        ph = Math.min(250, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int x = px + 12, w = pw - 24;
        boolean ed = editable();
        EditBox typeBox = new EditBox(font, x, py + 52, w / 2 - 4, 16, Component.translatable("closelook.field.relation_type"));
        typeBox.setMaxLength(BoardRules.MAX_RELATION_TYPE);
        typeBox.setValue(type);
        typeBox.setResponder(s -> type = s);
        typeBox.setEditable(ed);
        addRenderableWidget(typeBox);
        EditBox labelBox = new EditBox(font, x + w / 2 + 4, py + 52, w / 2 - 4, 16, Component.translatable("closelook.field.relation_label"));
        labelBox.setMaxLength(BoardRules.MAX_RELATION_LABEL);
        labelBox.setValue(label);
        labelBox.setResponder(s -> label = s);
        labelBox.setEditable(ed);
        addRenderableWidget(labelBox);
        if (ed) {
            MultiLineEditBox descBox = new MultiLineEditBox(font, x, py + 84, w, 54, Component.translatable("closelook.field.description"),
                    Component.translatable("closelook.field.description"));
            descBox.setCharacterLimit(BoardRules.MAX_RELATION_DESCRIPTION);
            descBox.setValue(description);
            descBox.setValueListener(s -> description = s);
            addRenderableWidget(descBox);
        }
        swatches = new ColorSwatches(x, py + 160, color, ed);

        int by = py + ph - 28;
        if (!ed) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                    .bounds(px + (pw - 100) / 2, by, 100, 20).build());
            return;
        }
        int count = relationId == null ? 2 : 3;
        int bw = (pw - 24 - (count - 1) * 4) / count;
        int bx = px + 12;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(relationId == null ? "closelook.button.create" : "closelook.button.save"),
                b -> save()).bounds(bx, by, bw, 20).build());
        bx += bw + 4;
        if (relationId != null) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove"), b -> remove())
                    .bounds(bx, by, bw, 20).build());
            bx += bw + 4;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(bx, by, bw, 20).build());
    }

    private void save() {
        var ctx = board.view().context();
        if (relationId == null)
            board.send(C2SBoardOp.addRelation(board.investigationId(), ctx, from, to, swatches.color(), type, label, description));
        else
            board.send(C2SBoardOp.editRelation(board.investigationId(), ctx, relationId, swatches.color(), type, label, description));
        onClose();
    }

    private void remove() {
        Minecraft.getInstance().setScreen(new ConfirmScreen(yes -> {
            if (yes) board.send(C2SBoardOp.removeRelation(board.investigationId(), board.view().context(), relationId));
            Minecraft.getInstance().setScreen(board);
        }, Component.translatable("closelook.board.confirm.delete_relation"), Component.literal(label)));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        int x = px + 12, w = pw - 24;
        String ends = titleOf(from) + "  →  " + titleOf(to);
        g.drawString(font, CloseLookUi.ellipsize(font, ends, w), x, py + 28, CloseLookUi.PAPER, false);
        g.drawString(font, Component.translatable("closelook.field.relation_type"), x, py + 42, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.field.relation_label"), x + w / 2 + 4, py + 42, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.field.description"), x, py + 74, CloseLookUi.LABEL, false);
        if (!editable()) {
            g.fill(x, py + 84, x + w, py + 138, 0xFFF3EBC8);
            g.drawWordWrap(font, Component.literal(description), x + 4, py + 88, w - 8, CloseLookUi.INK);
        }
        g.drawString(font, Component.translatable("closelook.field.color"), x, py + 148, CloseLookUi.LABEL, false);
        swatches.render(g, mx, my);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (swatches != null && swatches.click(mx, my)) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(board);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
