package br.com.closelook.client.screen;

import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.HistoryEntry;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.InvestigationView;
import br.com.closelook.network.packets.C2SCloseView;
import br.com.closelook.network.packets.C2SOpenBoard;
import br.com.closelook.network.packets.C2SRequestInvestigationList;
import br.com.closelook.network.packets.C2SRequestMembers;
import br.com.closelook.network.packets.C2SUnlinkBlock;
import br.com.closelook.network.packets.C2SUpdateInvestigationInfo;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * Interface de uma investigação: dados gerais, participantes, contagem de elementos e histórico.
 * Campos só são editáveis quando o servidor informou a permissão correspondente; o servidor
 * valida novamente ao receber a alteração.
 */
public class InvestigationOverviewScreen extends Screen implements InvestigationScreen {
    private InvestigationView view;
    private boolean canEdit;
    /** Revisão sobre a qual o texto em edição foi baseado (detecção de edição concorrente). */
    private long editRevision;
    private EditBox nameBox;
    private MultiLineEditBox descBox;
    private int px, py, pw, ph;

    public InvestigationOverviewScreen(InvestigationView view) {
        super(Component.literal(view.name()));
        this.view = view;
        this.canEdit = view.can(InvestigationPermission.EDIT_SETTINGS);
        this.editRevision = view.revision();
    }

    @Override
    public UUID investigationId() {
        return view.id();
    }

    private boolean hasUnsavedEdits() {
        return nameBox != null && descBox != null
                && (!nameBox.getValue().equals(view.name()) || !descBox.getValue().equals(view.description()));
    }

    /**
     * Aplica dados novos do servidor. Numa atualização vinda de outro jogador, texto ainda não salvo é
     * mantido junto com a revisão antiga: ao salvar, o servidor acusa o conflito em vez de sobrescrever.
     */
    public void update(InvestigationView newView, boolean refresh) {
        boolean keepEdits = refresh && hasUnsavedEdits();
        if (!keepEdits) {
            nameBox = null;
            descBox = null;
            editRevision = newView.revision();
        }
        view = newView;
        canEdit = newView.can(InvestigationPermission.EDIT_SETTINGS);
        rebuildWidgets();
    }

    @Override
    protected void init() {
        pw = Math.min(440, width - 20);
        ph = Math.min(300, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int colW = pw / 2 - 15;
        int lx = px + 10;

        if (canEdit) {
            String keepName = nameBox != null ? nameBox.getValue() : view.name();
            String keepDesc = descBox != null ? descBox.getValue() : view.description();
            nameBox = new EditBox(font, lx, py + 42, colW, 16, Component.translatable("closelook.field.name"));
            nameBox.setMaxLength(Investigation.MAX_NAME);
            nameBox.setValue(keepName);
            addRenderableWidget(nameBox);
            descBox = new MultiLineEditBox(font, lx, py + 76, colW, 52, Component.translatable("closelook.field.description"),
                    Component.translatable("closelook.field.description"));
            descBox.setCharacterLimit(Investigation.MAX_DESCRIPTION);
            descBox.setValue(keepDesc);
            addRenderableWidget(descBox);
        }

        // Botões em duas fileiras (cabem os nomes inteiros): ações em cima, navegação embaixo.
        int count = 6 + (canEdit ? 1 : 0) + (view.canUnlink() ? 1 : 0);
        int perRow = (count + 1) / 2;
        int bw = (pw - 20 - (perRow - 1) * 4) / perRow;
        int[] slot = {0};
        java.util.function.IntSupplier nextX = () -> px + 10 + (slot[0] % perRow) * (bw + 4);
        int by = py + ph - 50;
        int bx = nextX.getAsInt();
        if (canEdit) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save"), b -> save())
                    .bounds(bx, by, bw, 20).build());
            slot[0]++;
            bx = nextX.getAsInt();
            by = py + ph - 50 + (slot[0] / perRow) * 24;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open_board"),
                b -> NetworkHandler.sendToServer(new C2SOpenBoard(view.id(), view.context()))).bounds(bx, by, bw, 20).build());
        slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.members", view.members().size()),
                b -> NetworkHandler.sendToServer(new C2SRequestMembers(view.id(), view.context()))).bounds(bx, by, bw, 20).build());
        slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.questions"),
                b -> NetworkHandler.sendToServer(br.com.closelook.network.packets.C2SQuestionOp.list(view.id(), view.context())))
                .bounds(bx, by, bw, 20).build());
        slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.history"),
                b -> minecraft.setScreen(new HistoryScreen(this, view.name(), view.history()))).bounds(bx, by, bw, 20).build());
        slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.investigation_list"),
                b -> NetworkHandler.sendToServer(new C2SRequestInvestigationList(view.context()))).bounds(bx, by, bw, 20).build());
        slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        if (view.canUnlink()) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.unlink"),
                    b -> NetworkHandler.sendToServer(new C2SUnlinkBlock(view.context()))).bounds(bx, by, bw, 20).build());
            slot[0]++;
        bx = nextX.getAsInt();
        by = py + ph - 50 + (slot[0] / perRow) * 24;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose()).bounds(bx, by, bw, 20).build());
    }

    private void save() {
        NetworkHandler.sendToServer(new C2SUpdateInvestigationInfo(view.id(), editRevision, nameBox.getValue(),
                descBox.getValue(), view.context()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, CloseLookUi.ellipsize(font, view.name(), pw - 140), px + 10, py + 8, CloseLookUi.PAPER, false);
        Component role = Component.translatable("closelook.screen.overview.your_role",
                Component.translatable("closelook.role." + view.roleKey()));
        g.drawString(font, role, px + pw - 10 - font.width(role), py + 8, CloseLookUi.MUTED, false);

        int colW = pw / 2 - 15;
        int lx = px + 10;
        int rx = px + pw / 2 + 5;

        // Coluna esquerda: dados gerais
        if (canEdit) {
            g.drawString(font, Component.translatable("closelook.field.name"), lx, py + 31, CloseLookUi.LABEL, false);
            g.drawString(font, Component.translatable("closelook.field.description"), lx, py + 65, CloseLookUi.LABEL, false);
        } else {
            CloseLookUi.section(g, font, Component.translatable("closelook.field.description"), lx, py + 30, colW);
            String desc = view.description().isEmpty() ? "-" : view.description();
            g.drawWordWrap(font, Component.literal(desc), lx, py + 44, colW, CloseLookUi.PAPER);
        }
        int iy = py + 136;
        CloseLookUi.section(g, font, Component.translatable("closelook.screen.overview.details"), lx, iy, colW);
        iy += 14;
        g.drawString(font, Component.translatable("closelook.screen.overview.owner", view.ownerName()), lx, iy, CloseLookUi.PAPER, false);
        iy += 11;
        g.drawString(font, Component.translatable("closelook.screen.overview.created", CloseLookUi.date(view.createdAt())), lx, iy, CloseLookUi.PAPER, false);
        iy += 11;
        g.drawString(font, Component.translatable("closelook.screen.overview.modified", CloseLookUi.date(view.modifiedAt())), lx, iy, CloseLookUi.PAPER, false);
        iy += 11;
        g.drawString(font, Component.translatable("closelook.screen.overview.elements", view.totalElements()), lx, iy, CloseLookUi.PAPER, false);
        iy += 11;
        StringBuilder counts = new StringBuilder();
        for (ElementType t : ElementType.values()) {
            Integer c = view.counts().get(t);
            if (c == null || c == 0) continue;
            if (counts.length() > 0) counts.append(", ");
            counts.append(Component.translatable(t.translationKey()).getString()).append(": ").append(c);
        }
        if (counts.length() > 0) {
            g.drawWordWrap(font, Component.literal(counts.toString()), lx, iy, colW, CloseLookUi.MUTED);
            // Avança o quanto o texto realmente ocupou (não sobrepõe "Trancada"/"Arquivada").
            iy += font.split(Component.literal(counts.toString()), colW).size() * 9 + 3;
        }
        if (view.locked()) {
            g.drawString(font, Component.translatable("closelook.label.locked"), lx, iy, CloseLookUi.ACCENT, false);
            iy += 11;
        }
        if (view.archived()) g.drawString(font, Component.translatable("closelook.label.archived"), lx, iy, CloseLookUi.ACCENT, false);

        // Coluna direita: participantes e histórico
        int ry = py + 30;
        CloseLookUi.section(g, font, Component.translatable("closelook.screen.overview.members", view.members().size()), rx, ry, colW);
        ry += 14;
        int shownMembers = 0;
        for (InvestigationView.MemberLine m : view.members()) {
            if (shownMembers++ >= 6) {
                g.drawString(font, "…", rx, ry, CloseLookUi.MUTED, false);
                ry += 11;
                break;
            }
            Component r = Component.translatable("closelook.role." + m.roleKey());
            g.drawString(font, CloseLookUi.ellipsize(font, m.name(), colW - font.width(r) - 8), rx, ry, CloseLookUi.PAPER, false);
            g.drawString(font, r, rx + colW - font.width(r), ry, CloseLookUi.MUTED, false);
            ry += 11;
        }
        ry += 6;
        CloseLookUi.section(g, font, Component.translatable("closelook.screen.overview.history"), rx, ry, colW);
        ry += 14;
        int maxY = py + ph - 56;
        for (HistoryEntry h : view.history()) {
            if (ry + 10 > maxY) break;
            String line = CloseLookUi.date(h.time()).substring(0, 5) + " " + h.actorName() + ": "
                    + Component.translatableWithFallback("closelook.history." + h.action(),
                    h.action().replace('_', ' ') + (h.detail().isEmpty() ? "" : " " + h.detail()), h.detail()).getString();
            g.drawString(font, CloseLookUi.ellipsize(font, line, colW), rx, ry, CloseLookUi.MUTED, false);
            ry += 10;
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        NetworkHandler.sendToServer(new C2SCloseView());
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
