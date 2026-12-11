package br.com.closelook.client.screen;

import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.MembersView;
import br.com.closelook.network.packets.C2SCancelInvite;
import br.com.closelook.network.packets.C2SCloseView;
import br.com.closelook.network.packets.C2SMemberAction;
import br.com.closelook.network.packets.C2SOpenInvestigation;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Gerenciamento de participantes: lista (proprietário, participantes e convites pendentes) e painel
 * do item selecionado com papel, permissões individuais, remoção e transferência de propriedade.
 * Os controles seguem as permissões informadas pelo servidor, que revalida cada ação.
 */
public class MembersScreen extends Screen implements InvestigationScreen {
    private static final int ROW_H = 22;
    /** Permissões ajustáveis individualmente (VIEW é implícita e as do proprietário não são concedidas). */
    public static final List<InvestigationPermission> ADJUSTABLE = adjustable();

    private enum RowKind {OWNER, MEMBER, HEADER, INVITE}

    private record Row(RowKind kind, UUID id, int index) {
    }

    private MembersView view;
    private final List<Row> rows = new ArrayList<>();
    private UUID selected;
    private int scroll;
    /** Remoção/saída exige um segundo clique de confirmação. */
    private boolean confirmRemove;

    private int px, py, pw, ph;
    private int listX, listY, listW, listH;
    private int rx, rw;

    public MembersScreen(MembersView view) {
        super(Component.translatable("closelook.screen.members.title"));
        this.view = view;
        this.selected = view.ownerId();
        buildRows();
    }

    private static List<InvestigationPermission> adjustable() {
        List<InvestigationPermission> out = new ArrayList<>();
        for (InvestigationPermission p : InvestigationPermission.values())
            if (!p.isOwnerOnly() && p != InvestigationPermission.VIEW) out.add(p);
        return List.copyOf(out);
    }

    @Override
    public UUID investigationId() {
        return view.investigationId();
    }

    public MembersView view() {
        return view;
    }

    public void update(MembersView newView) {
        view = newView;
        buildRows();
        if (rows.stream().noneMatch(r -> r.id() != null && r.id().equals(selected))) selected = view.ownerId();
        confirmRemove = false;
        rebuildWidgets();
    }

    private void buildRows() {
        rows.clear();
        rows.add(new Row(RowKind.OWNER, view.ownerId(), -1));
        for (int i = 0; i < view.members().size(); i++) rows.add(new Row(RowKind.MEMBER, view.members().get(i).id(), i));
        if (!view.invites().isEmpty()) {
            rows.add(new Row(RowKind.HEADER, null, -1));
            for (int i = 0; i < view.invites().size(); i++)
                rows.add(new Row(RowKind.INVITE, view.invites().get(i).id(), i));
        }
    }

    private Row selectedRow() {
        for (Row r : rows) if (r.id() != null && r.id().equals(selected)) return r;
        return rows.get(0);
    }

    private UUID self() {
        return Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
    }

    private boolean canRemove(MembersView.Member m) {
        if (m.id().equals(self())) return true;
        if (view.can(InvestigationPermission.CHANGE_PERMISSIONS)) return true;
        return view.can(InvestigationPermission.MANAGE_MEMBERS) && m.role() != InvestigationRole.ADMIN;
    }

    @Override
    protected void init() {
        pw = Math.min(460, width - 20);
        ph = Math.min(290, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listX = px + 10;
        listY = py + 30;
        listW = Math.min(170, pw / 2 - 20);
        listH = ph - 30 - 36;
        rx = listX + listW + 12;
        rw = px + pw - 10 - rx;

        Row row = selectedRow();
        if (row.kind() == RowKind.MEMBER) initMemberPanel(view.members().get(row.index()));
        else if (row.kind() == RowKind.INVITE) initInvitePanel(view.invites().get(row.index()));

        // Rodapé
        boolean inviteAvailable = view.can(InvestigationPermission.INVITE) && view.invitesEnabled()
                && view.participantCount() < view.maxParticipants();
        int count = inviteAvailable ? 3 : 2;
        int by = py + ph - 28;
        int bw = (pw - 20 - (count - 1) * 4) / count;
        int bx = px + 10;
        if (inviteAvailable) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.invite_player"),
                    b -> Minecraft.getInstance().setScreen(new InviteScreen(this))).bounds(bx, by, bw, 20).build());
            bx += bw + 4;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"),
                b -> NetworkHandler.sendToServer(new C2SOpenInvestigation(view.investigationId(), view.context())))
                .bounds(bx, by, bw, 20).build());
        bx += bw + 4;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose()).bounds(bx, by, bw, 20).build());
    }

    private void initMemberPanel(MembersView.Member m) {
        int y = py + 74;
        if (view.can(InvestigationPermission.CHANGE_PERMISSIONS)) {
            InvestigationRole[] roles = InvestigationRole.values();
            int w = (rw - (roles.length - 1) * 3) / roles.length;
            for (int i = 0; i < roles.length; i++) {
                InvestigationRole role = roles[i];
                Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(role.translationKey()),
                        x -> action(m.id(), C2SMemberAction.Action.SET_ROLE, role.name()))
                        .bounds(rx + i * (w + 3), y, w, 16).build());
                b.active = m.role() != role;
            }
            y += 32;
            int cw = (rw - 3) / 2;
            for (int i = 0; i < ADJUSTABLE.size(); i++) {
                InvestigationPermission p = ADJUSTABLE.get(i);
                boolean on = m.effective().contains(p);
                Component label = Component.literal(on ? "✔ " : "✘ ").append(Component.translatable(p.translationKey()));
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(label, x -> action(m.id(),
                                on ? C2SMemberAction.Action.REVOKE : C2SMemberAction.Action.GRANT, p.name()))
                        .bounds(rx + (i % 2) * (cw + 3), y + (i / 2) * 18, cw, 16).build());
            }
        }

        int by = py + ph - 52;
        List<Button> actions = new ArrayList<>();
        boolean isSelf = m.id().equals(self());
        if (canRemove(m)) {
            String key = confirmRemove ? "closelook.button.confirm" : isSelf ? "closelook.button.leave" : "closelook.button.remove_member";
            actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(key), b -> {
                if (!confirmRemove) {
                    confirmRemove = true;
                    rebuildWidgets();
                } else {
                    action(m.id(), C2SMemberAction.Action.REMOVE, "");
                }
            }).build());
        }
        if (view.can(InvestigationPermission.TRANSFER_OWNERSHIP) && !isSelf) {
            actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.transfer_ownership"),
                    b -> Minecraft.getInstance().setScreen(new TransferOwnershipScreen(this, m))).build());
        }
        layoutRow(actions, by);
    }

    private void initInvitePanel(MembersView.PendingInvite inv) {
        if (!inv.cancellable()) return;
        List<Button> actions = new ArrayList<>();
        actions.add(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.cancel_invite"),
                b -> NetworkHandler.sendToServer(new C2SCancelInvite(inv.id(), view.context()))).build());
        layoutRow(actions, py + ph - 52);
    }

    private void layoutRow(List<Button> buttons, int y) {
        if (buttons.isEmpty()) return;
        int w = (rw - (buttons.size() - 1) * 4) / buttons.size();
        for (int i = 0; i < buttons.size(); i++) {
            Button b = buttons.get(i);
            b.setX(rx + i * (w + 4));
            b.setY(y);
            b.setWidth(w);
            b.setHeight(20);
            addRenderableWidget(b);
        }
    }

    private void action(UUID target, C2SMemberAction.Action action, String argument) {
        NetworkHandler.sendToServer(new C2SMemberAction(view.investigationId(), target, action, argument, view.context()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        String inv = CloseLookUi.ellipsize(font, view.investigationName(), pw / 2 - 20);
        g.drawString(font, inv, px + pw - 10 - font.width(inv), py + 8, CloseLookUi.MUTED, false);

        renderList(g, mx, my);
        g.fill(rx - 6, listY, rx - 5, listY + listH, CloseLookUi.FOLDER_EDGE);

        Row row = selectedRow();
        switch (row.kind()) {
            case OWNER -> renderOwner(g);
            case MEMBER -> renderMember(g, view.members().get(row.index()));
            case INVITE -> renderInvite(g, view.invites().get(row.index()));
            default -> {
            }
        }
        Component count = Component.translatable("closelook.screen.members.count", view.participantCount(), view.maxParticipants());
        g.drawString(font, count, listX, py + ph - 40, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
    }

    private void renderList(GuiGraphics g, int mx, int my) {
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int y = listY + i * ROW_H - scroll;
            if (y + ROW_H < listY || y > listY + listH) continue;
            if (r.kind() == RowKind.HEADER) {
                g.drawString(font, Component.translatable("closelook.screen.members.pending"), listX + 2, y + 9, CloseLookUi.LABEL, false);
                continue;
            }
            boolean hover = CloseLookUi.inside(mx, my, listX, y, listW, ROW_H - 2) && my >= listY && my < listY + listH;
            boolean sel = r.id().equals(selected);
            CloseLookUi.paper(g, listX, y, listW - 2, ROW_H - 3, hover || sel);
            if (sel) g.fill(listX + listW - 5, y, listX + listW - 2, y + ROW_H - 3, CloseLookUi.ACCENT);
            String name;
            Component role;
            boolean online;
            if (r.kind() == RowKind.OWNER) {
                name = view.ownerName();
                role = Component.translatable("closelook.role.owner");
                online = view.ownerOnline();
            } else if (r.kind() == RowKind.MEMBER) {
                MembersView.Member m = view.members().get(r.index());
                name = m.name();
                role = Component.translatable(m.role().translationKey());
                online = m.online();
            } else {
                MembersView.PendingInvite p = view.invites().get(r.index());
                name = p.inviteeName();
                role = Component.translatable("closelook.screen.members.invited");
                online = false;
            }
            int roleW = font.width(role);
            g.fill(listX + 7, y + 7, listX + 11, y + 11, online ? 0xFF3F8F3A : 0xFF8A8174);
            g.drawString(font, CloseLookUi.ellipsize(font, name, listW - 26 - roleW), listX + 15, y + 6, CloseLookUi.INK, false);
            g.drawString(font, role, listX + listW - 9 - roleW, y + 6, CloseLookUi.INK_SOFT, false);
        }
        g.disableScissor();
    }

    private int header(GuiGraphics g, String name, Component sub) {
        g.drawString(font, CloseLookUi.ellipsize(font, name, rw), rx, py + 32, CloseLookUi.PAPER, false);
        g.drawString(font, sub, rx, py + 44, CloseLookUi.MUTED, false);
        return py + 60;
    }

    private void renderOwner(GuiGraphics g) {
        int y = header(g, view.ownerName(), Component.translatable("closelook.role.owner")
                .append(" · ").append(Component.translatable(view.ownerOnline() ? "closelook.label.online" : "closelook.label.offline")));
        g.drawWordWrap(font, Component.translatable("closelook.screen.members.owner_info"), rx, y, rw, CloseLookUi.LABEL);
    }

    private void renderMember(GuiGraphics g, MembersView.Member m) {
        header(g, m.name(), Component.translatable(m.role().translationKey())
                .append(" · ").append(Component.translatable(m.online() ? "closelook.label.online" : "closelook.label.offline"))
                .append(" · ").append(Component.translatable("closelook.screen.members.joined", CloseLookUi.date(m.joinedAt()))));
        if (view.can(InvestigationPermission.CHANGE_PERMISSIONS)) {
            CloseLookUi.section(g, font, Component.translatable("closelook.screen.members.role"), rx, py + 60, rw);
            CloseLookUi.section(g, font, Component.translatable("closelook.screen.members.permissions"), rx, py + 92, rw);
        } else {
            CloseLookUi.section(g, font, Component.translatable("closelook.screen.members.permissions"), rx, py + 60, rw);
            renderPermissionList(g, m.effective(), py + 74);
        }
        if (confirmRemove) {
            Component warn = Component.translatable(m.id().equals(self()) ? "closelook.screen.members.confirm_leave"
                    : "closelook.screen.members.confirm_remove", m.name());
            g.drawString(font, CloseLookUi.ellipsize(font, warn.getString(), rw), rx, py + ph - 64, CloseLookUi.ACCENT, false);
        }
    }

    private void renderInvite(GuiGraphics g, MembersView.PendingInvite inv) {
        int y = header(g, inv.inviteeName(), Component.translatable("closelook.screen.members.invite_info",
                inv.inviterName(), CloseLookUi.date(inv.createdAt())));
        g.drawString(font, Component.translatable("closelook.screen.members.initial_role",
                Component.translatable(inv.role().translationKey())), rx, y, CloseLookUi.PAPER, false);
        CloseLookUi.section(g, font, Component.translatable("closelook.screen.members.initial_permissions"), rx, y + 14, rw);
        renderPermissionList(g, inv.permissions(), y + 28);
    }

    private void renderPermissionList(GuiGraphics g, EnumSet<InvestigationPermission> perms, int y) {
        int cw = (rw - 3) / 2;
        for (int i = 0; i < ADJUSTABLE.size(); i++) {
            InvestigationPermission p = ADJUSTABLE.get(i);
            boolean on = perms.contains(p);
            String line = (on ? "✔ " : "✘ ") + Component.translatable(p.translationKey()).getString();
            g.drawString(font, CloseLookUi.ellipsize(font, line, cw), rx + (i % 2) * (cw + 3), y + (i / 2) * 12,
                    on ? CloseLookUi.PAPER : CloseLookUi.MUTED, false);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || !CloseLookUi.inside(mx, my, listX, listY, listW, listH)) return false;
        int index = (int) ((my - listY + scroll) / ROW_H);
        if (index < 0 || index >= rows.size()) return false;
        Row r = rows.get(index);
        if (r.id() == null || r.id().equals(selected)) return false;
        selected = r.id();
        confirmRemove = false;
        rebuildWidgets();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!CloseLookUi.inside(mx, my, listX, listY, listW, listH)) return false;
        int max = Math.max(0, rows.size() * ROW_H - listH);
        scroll = (int) Math.max(0, Math.min(max, scroll - delta * 12));
        return true;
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
