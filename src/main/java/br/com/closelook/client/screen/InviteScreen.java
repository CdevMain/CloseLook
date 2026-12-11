package br.com.closelook.client.screen;

import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.MembersView;
import br.com.closelook.network.dto.PlayerMatch;
import br.com.closelook.network.packets.C2SInvitePlayer;
import br.com.closelook.network.packets.C2SSearchPlayers;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Envio de convite: pesquisar o nome de um jogador, escolher o papel, ajustar as permissões
 * iniciais e confirmar. Quem não controla permissões só oferece as que ele mesmo possui.
 */
public class InviteScreen extends Screen implements InvestigationScreen {
    private static final int ROW_H = 18;
    private static final long SEARCH_DELAY_MS = 250;

    private final MembersScreen parent;
    private EditBox searchBox;
    private String query = "";
    private long typedAt;
    private String sentQuery = "";
    private String resultsQuery = null;
    private List<PlayerMatch> results = List.of();
    private PlayerMatch selected;
    private InvestigationRole role = InvestigationRole.READER;
    private EnumSet<InvestigationPermission> perms;

    private int px, py, pw, ph;
    private int lx, lw, resultsY, rx, rw;

    public InviteScreen(MembersScreen parent) {
        super(Component.translatable("closelook.screen.invite.title"));
        this.parent = parent;
        this.perms = defaultsFor(role);
    }

    public MembersScreen parent() {
        return parent;
    }

    @Override
    public UUID investigationId() {
        return parent.investigationId();
    }

    private MembersView view() {
        return parent.view();
    }

    private boolean fullControl() {
        return view().can(InvestigationPermission.CHANGE_PERMISSIONS);
    }

    /** Permissão que quem convida pode oferecer. */
    private boolean offerable(InvestigationPermission p) {
        return fullControl() || view().can(p);
    }

    private EnumSet<InvestigationPermission> defaultsFor(InvestigationRole r) {
        EnumSet<InvestigationPermission> set = EnumSet.copyOf(r.defaults());
        set.removeIf(p -> !offerable(p));
        set.add(InvestigationPermission.VIEW);
        return set;
    }

    public void setResults(String forQuery, List<PlayerMatch> list) {
        resultsQuery = forQuery;
        results = list;
        if (selected != null && list.stream().noneMatch(m -> m.id().equals(selected.id()))) selected = null;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        pw = Math.min(440, width - 20);
        ph = Math.min(280, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        lx = px + 10;
        lw = Math.min(170, pw / 2 - 20);
        rx = lx + lw + 12;
        rw = px + pw - 10 - rx;

        searchBox = new EditBox(font, lx, py + 42, lw, 16, Component.translatable("closelook.field.player_name"));
        searchBox.setMaxLength(C2SSearchPlayers.MAX_QUERY);
        searchBox.setValue(query);
        searchBox.setResponder(s -> {
            query = s;
            typedAt = Util.getMillis();
        });
        addRenderableWidget(searchBox);
        setInitialFocus(searchBox);
        resultsY = py + 64;

        // Papel inicial
        InvestigationRole[] roles = fullControl() ? InvestigationRole.values()
                : new InvestigationRole[]{InvestigationRole.EDITOR, InvestigationRole.READER};
        int w = (rw - (roles.length - 1) * 3) / roles.length;
        for (int i = 0; i < roles.length; i++) {
            InvestigationRole r = roles[i];
            Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(r.translationKey()), x -> {
                role = r;
                perms = defaultsFor(r);
                rebuildWidgets();
            }).bounds(rx + i * (w + 3), py + 42, w, 16).build());
            b.active = role != r;
        }

        // Permissões iniciais
        int cw = (rw - 3) / 2;
        List<InvestigationPermission> adjustable = MembersScreen.ADJUSTABLE;
        for (int i = 0; i < adjustable.size(); i++) {
            InvestigationPermission p = adjustable.get(i);
            boolean on = perms.contains(p);
            Component label = Component.literal(on ? "✔ " : "✘ ").append(Component.translatable(p.translationKey()));
            Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(label, x -> {
                if (perms.contains(p)) perms.remove(p);
                else perms.add(p);
                rebuildWidgets();
            }).bounds(rx + (i % 2) * (cw + 3), py + 78 + (i / 2) * 18, cw, 16).build());
            b.active = offerable(p);
        }

        int by = py + ph - 28;
        int bw = (pw - 24) / 2;
        Button send = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.send_invite"), b -> send())
                .bounds(px + 10, by, bw, 20).build());
        send.active = selected != null;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"),
                b -> Minecraft.getInstance().setScreen(parent)).bounds(px + 14 + bw, by, bw, 20).build());
    }

    private void send() {
        if (selected == null) return;
        NetworkHandler.sendToServer(new C2SInvitePlayer(view().investigationId(), selected.id(), role,
                EnumSet.copyOf(perms), view().context()));
    }

    @Override
    public void tick() {
        super.tick();
        searchBox.tick();
        String q = query.trim();
        if (!q.isEmpty() && !q.equals(sentQuery) && Util.getMillis() - typedAt >= SEARCH_DELAY_MS) {
            sentQuery = q;
            NetworkHandler.sendToServer(new C2SSearchPlayers(view().investigationId(), q));
        }
        if (q.isEmpty() && !sentQuery.isEmpty()) {
            sentQuery = "";
            setResults(null, List.of());
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        String inv = CloseLookUi.ellipsize(font, view().investigationName(), pw / 2 - 20);
        g.drawString(font, inv, px + pw - 10 - font.width(inv), py + 8, CloseLookUi.MUTED, false);

        g.drawString(font, Component.translatable("closelook.screen.invite.search"), lx, py + 30, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.screen.invite.role"), rx, py + 30, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.screen.invite.permissions"), rx, py + 66, CloseLookUi.LABEL, false);

        int maxRows = Math.max(1, (py + ph - 40 - resultsY) / ROW_H);
        if (query.trim().isEmpty()) {
            g.drawWordWrap(font, Component.translatable("closelook.screen.invite.hint"), lx, resultsY + 4, lw, CloseLookUi.MUTED);
        } else if (results.isEmpty() && query.trim().equals(resultsQuery)) {
            g.drawWordWrap(font, Component.translatable("closelook.screen.invite.no_results"), lx, resultsY + 4, lw, CloseLookUi.MUTED);
        }
        for (int i = 0; i < Math.min(maxRows, results.size()); i++) {
            PlayerMatch m = results.get(i);
            int y = resultsY + i * ROW_H;
            boolean sel = selected != null && selected.id().equals(m.id());
            CloseLookUi.paper(g, lx, y, lw - 2, ROW_H - 2, sel || CloseLookUi.inside(mx, my, lx, y, lw, ROW_H - 2));
            g.fill(lx + 7, y + 6, lx + 11, y + 10, m.online() ? 0xFF3F8F3A : 0xFF8A8174);
            g.drawString(font, CloseLookUi.ellipsize(font, m.name(), lw - 24), lx + 15, y + 5, CloseLookUi.INK, false);
        }
        Component target = selected == null ? Component.translatable("closelook.screen.invite.none_selected")
                : Component.translatable("closelook.screen.invite.selected", selected.name(),
                Component.translatable(role.translationKey()));
        g.drawString(font, CloseLookUi.ellipsize(font, target.getString(), pw - 20), px + 10, py + ph - 42,
                selected == null ? CloseLookUi.MUTED : CloseLookUi.PAPER, false);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0 || mx < lx || mx >= lx + lw || my < resultsY) return false;
        int index = (int) ((my - resultsY) / ROW_H);
        int maxRows = Math.max(1, (py + ph - 40 - resultsY) / ROW_H);
        if (index < 0 || index >= Math.min(maxRows, results.size())) return false;
        selected = results.get(index);
        rebuildWidgets();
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
