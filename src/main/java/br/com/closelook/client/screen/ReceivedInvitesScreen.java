package br.com.closelook.client.screen;

import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.ReceivedInvite;
import br.com.closelook.network.packets.C2SRequestInvestigationList;
import br.com.closelook.network.packets.C2SRespondInvite;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Convites recebidos pelo jogador: aceitar ou recusar cada um. Ao aceitar, a investigação passa a
 * aparecer na lista de investigações compartilhadas.
 */
public class ReceivedInvitesScreen extends Screen {
    private static final int CARD_H = 46;
    private static final int CARD_GAP = 4;

    private List<ReceivedInvite> invites;
    private final AccessContext back;
    private int page;
    private int px, py, pw, ph, perPage;

    public ReceivedInvitesScreen(List<ReceivedInvite> invites, AccessContext back) {
        super(Component.translatable("closelook.screen.invites.title"));
        this.invites = invites;
        this.back = back;
    }

    public void update(List<ReceivedInvite> list) {
        invites = list;
        rebuildWidgets();
    }

    @Override
    protected void init() {
        pw = Math.min(360, width - 20);
        ph = Math.min(250, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        perPage = Math.max(1, (ph - 30 - 36) / (CARD_H + CARD_GAP));
        int pages = Math.max(1, (invites.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        int start = page * perPage;
        for (int i = start; i < Math.min(invites.size(), start + perPage); i++) {
            ReceivedInvite inv = invites.get(i);
            int cy = py + 30 + (i - start) * (CARD_H + CARD_GAP);
            int bx = px + pw - 10 - 2 * 64 - 4;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.accept"),
                    b -> NetworkHandler.sendToServer(new C2SRespondInvite(inv.id(), true))).bounds(bx, cy + 24, 64, 16).build());
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.decline"),
                    b -> NetworkHandler.sendToServer(new C2SRespondInvite(inv.id(), false))).bounds(bx + 68, cy + 24, 64, 16).build());
        }

        int by = py + ph - 28;
        if (pages > 1) {
            Button prev = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("<"), b -> {
                page--;
                rebuildWidgets();
            }).bounds(px + 10, by, 20, 20).build());
            prev.active = page > 0;
            Button next = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(">"), b -> {
                page++;
                rebuildWidgets();
            }).bounds(px + 34, by, 20, 20).build());
            next.active = page < pages - 1;
        }
        int bw = 90;
        if (back != null) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"),
                    b -> NetworkHandler.sendToServer(new C2SRequestInvestigationList(back)))
                    .bounds(px + pw - 10 - 2 * bw - 4, by, bw, 20).build());
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 10 - bw, by, bw, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        Component count = Component.translatable("closelook.screen.invites.count", invites.size());
        g.drawString(font, count, px + pw - 10 - font.width(count), py + 8, CloseLookUi.MUTED, false);
        if (invites.isEmpty()) {
            Component empty = Component.translatable("closelook.screen.invites.empty");
            g.drawString(font, empty, px + (pw - font.width(empty)) / 2, py + 60, CloseLookUi.MUTED, false);
        }
        int start = page * perPage;
        for (int i = start; i < Math.min(invites.size(), start + perPage); i++) {
            ReceivedInvite inv = invites.get(i);
            int cy = py + 30 + (i - start) * (CARD_H + CARD_GAP);
            int cw = pw - 20;
            CloseLookUi.paper(g, px + 10, cy, cw, CARD_H, false);
            g.drawString(font, CloseLookUi.ellipsize(font, inv.investigationName(), cw - 20), px + 18, cy + 5, CloseLookUi.INK, false);
            Component from = Component.translatable("closelook.screen.invites.from", inv.inviterName(), inv.ownerName());
            g.drawString(font, CloseLookUi.ellipsize(font, from.getString(), cw - 20), px + 18, cy + 15, CloseLookUi.INK_SOFT, false);
            long extra = inv.permissions().stream().filter(p -> p != InvestigationPermission.VIEW).count();
            Component role = Component.translatable("closelook.screen.invites.role",
                    Component.translatable(inv.role().translationKey()), extra);
            g.drawString(font, CloseLookUi.ellipsize(font, role.getString(), cw - 160), px + 18, cy + 28, CloseLookUi.INK_SOFT, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
