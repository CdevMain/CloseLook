package br.com.closelook.client.screen;

import br.com.closelook.board.BoardRules;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ColorSwatches;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.network.packets.C2SBoardOp;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Grupos do quadro: criar, renomear, mudar cor, excluir, recolher/expandir e mostrar no quadro.
 * Aberto a partir de um elemento, também coloca ou retira o elemento de um grupo.
 */
public class GroupsScreen extends Screen implements InvestigationScreen, BoardChild {
    private static final int ROW_H = 18;
    private final BoardScreen board;
    private final UUID elementId;
    /** null = criar novo grupo. */
    private UUID selected;
    private String name = "";
    private ColorSwatches swatches;
    private int scroll;
    private int px, py, pw, ph, listX, listY, listW, listH, rx, rw;

    public GroupsScreen(BoardScreen board, UUID elementId, UUID selected) {
        super(Component.translatable("closelook.screen.groups.title"));
        this.board = board;
        this.elementId = elementId;
        select(selected);
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    public UUID investigationId() {
        return board.investigationId();
    }

    private void select(UUID id) {
        InvestigationGroup g = id == null ? null : board.model().groups.get(id);
        selected = g == null ? null : g.id();
        name = g == null ? "" : g.name();
        int color = g == null ? BoardRules.PALETTE[3] : g.color();
        swatches = new ColorSwatches(0, 0, color, false);
        swatchColor = color;
    }

    private int swatchColor;

    private List<InvestigationGroup> groups() {
        return new ArrayList<>(board.model().groups.values());
    }

    private boolean canOrganize() {
        return board.can(InvestigationPermission.MOVE_ELEMENTS);
    }

    private InvestigationElement element() {
        return elementId == null ? null : board.model().elements.get(elementId);
    }

    @Override
    public void tick() {
        if (selected != null && !board.model().groups.containsKey(selected)) {
            select(null);
            rebuildWidgets();
        }
        if (elementId != null && element() == null) Minecraft.getInstance().setScreen(board);
    }

    @Override
    protected void init() {
        pw = Math.min(400, width - 20);
        ph = Math.min(250, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listX = px + 10;
        listY = py + 30;
        listW = Math.min(150, pw / 2 - 20);
        listH = ph - 30 - 36;
        rx = listX + listW + 12;
        rw = px + pw - 10 - rx;
        boolean org = canOrganize();

        EditBox nameBox = new EditBox(font, rx, py + 42, rw, 16, Component.translatable("closelook.field.group_name"));
        nameBox.setMaxLength(BoardRules.MAX_GROUP_NAME);
        nameBox.setValue(name);
        nameBox.setResponder(s -> name = s);
        nameBox.setEditable(org);
        addRenderableWidget(nameBox);
        swatches = new ColorSwatches(rx, py + 76, swatchColor, org);

        List<Button> actions = new ArrayList<>();
        UUID inv = board.investigationId();
        var ctx = board.view().context();
        InvestigationElement e = element();
        if (selected == null) {
            if (org) actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(e != null ? "closelook.button.create_group_with"
                    : "closelook.button.create_group"), b -> {
                if (name.isBlank()) return;
                board.send(C2SBoardOp.createGroup(inv, ctx, name, swatches.color(), e == null ? null : e.id()));
                if (e != null) onClose();
                else {
                    name = "";
                    rebuildWidgets();
                }
            }).build());
        } else {
            InvestigationGroup g = board.model().groups.get(selected);
            if (org) {
                actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save"), b -> {
                    if (!name.isBlank()) board.send(C2SBoardOp.editGroup(inv, ctx, g.id(), name, swatches.color()));
                }).build());
                actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove"), b -> board.deleteGroup(g)).build());
            }
            actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(board.isCollapsed(g.id()) ? "closelook.board.menu.expand"
                    : "closelook.board.menu.collapse"), b -> {
                board.toggleGroup(g.id());
                rebuildWidgets();
            }).build());
            if (!board.model().membersOf(g.id()).isEmpty())
                actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.show_on_board"), b -> {
                    board.focusGroup(g.id());
                    onClose();
                }).build());
            if (e != null && org) {
                boolean inside = g.id().equals(e.groupId());
                actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(inside ? "closelook.button.remove_from_group"
                        : "closelook.button.put_in_group"), b -> {
                    board.send(C2SBoardOp.setGroup(inv, ctx, e.id(), inside ? null : g.id()));
                    onClose();
                }).build());
            }
        }
        int y = py + 100;
        for (int i = 0; i < actions.size(); i++) {
            Button b = actions.get(i);
            int col = i % 2, row = i / 2;
            int bw = (rw - 4) / 2;
            b.setX(rx + col * (bw + 4));
            b.setY(y + row * 24);
            b.setWidth(actions.size() == 1 ? rw : bw);
            b.setHeight(20);
            addRenderableWidget(b);
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> onClose())
                .bounds(px + pw - 100, py + ph - 28, 90, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        InvestigationElement e = element();
        if (e != null) {
            String t = CloseLookUi.ellipsize(font, e.title(), pw / 2 - 20);
            g.drawString(font, t, px + pw - 10 - font.width(t), py + 8, CloseLookUi.MUTED, false);
        }
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        List<InvestigationGroup> list = groups();
        for (int i = 0; i <= list.size(); i++) {
            int y = listY + i * ROW_H - scroll;
            boolean isNew = i == 0;
            InvestigationGroup grp = isNew ? null : list.get(i - 1);
            boolean sel = isNew ? selected == null : grp.id().equals(selected);
            boolean hover = CloseLookUi.inside(mx, my, listX, y, listW, ROW_H - 2);
            CloseLookUi.paper(g, listX, y, listW - 2, ROW_H - 3, sel || hover);
            if (isNew) {
                g.drawString(font, Component.translatable("closelook.screen.groups.new"), listX + 8, y + 4, CloseLookUi.ACCENT, false);
            } else {
                g.fill(listX + 6, y + 4, listX + 13, y + 11, 0xFF000000 | grp.color());
                String count = String.valueOf(board.model().membersOf(grp.id()).size());
                String label = (board.isCollapsed(grp.id()) ? "▸ " : "▾ ") + grp.name();
                g.drawString(font, CloseLookUi.ellipsize(font, label, listW - 30 - font.width(count)), listX + 17, y + 4, CloseLookUi.INK, false);
                g.drawString(font, count, listX + listW - 8 - font.width(count), y + 4, CloseLookUi.INK_SOFT, false);
            }
        }
        g.disableScissor();
        g.drawString(font, Component.translatable("closelook.field.group_name"), rx, py + 32, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.field.color"), rx, py + 64, CloseLookUi.LABEL, false);
        swatches.render(g, mx, my);
        if (!canOrganize())
            g.drawWordWrap(font, Component.translatable("closelook.screen.groups.read_only"), rx, py + ph - 60, rw, CloseLookUi.MUTED);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (swatches.click(mx, my)) {
            swatchColor = swatches.color();
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || !CloseLookUi.inside(mx, my, listX, listY, listW, listH)) return false;
        int index = (int) ((my - listY + scroll) / ROW_H);
        List<InvestigationGroup> list = groups();
        if (index < 0 || index > list.size()) return false;
        select(index == 0 ? null : list.get(index - 1).id());
        rebuildWidgets();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, (groups().size() + 1) * ROW_H - listH);
        scroll = (int) Math.max(0, Math.min(max, scroll - delta * 12));
        return true;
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
