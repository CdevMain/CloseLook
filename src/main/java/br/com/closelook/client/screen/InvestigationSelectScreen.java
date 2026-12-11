package br.com.closelook.client.screen;

import br.com.closelook.investigation.Investigation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.InvestigationSummary;
import br.com.closelook.network.packets.C2SCreateInvestigation;
import br.com.closelook.network.packets.C2SLinkBlock;
import br.com.closelook.network.packets.C2SOpenInvestigation;
import br.com.closelook.network.packets.C2SRequestInvites;
import br.com.closelook.network.packets.S2CInvestigationList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Seleção de investigações (próprias e compartilhadas) e criação de novas.
 * Em modo de vínculo, escolher uma investigação a vincula à mesa/quadro de origem.
 */
public class InvestigationSelectScreen extends Screen {
    private static final int CARD_H = 32;
    private static final int CARD_GAP = 4;

    private final S2CInvestigationList data;
    private int tab;
    private int scroll;
    private boolean creating;
    private String draftName = "";
    private String draftDesc = "";
    private EditBox nameBox;
    private EditBox descBox;

    private int px, py, pw, ph;
    private int listX, listY, listW, listH;

    public InvestigationSelectScreen(S2CInvestigationList data) {
        super(Component.translatable("closelook.screen.select.title"));
        this.data = data;
        if (data.owned().isEmpty() && !data.shared().isEmpty() && !data.linkMode()) tab = 1;
    }

    public AccessContext context() {
        return data.context();
    }

    private List<InvestigationSummary> current() {
        return tab == 0 ? data.owned() : data.shared();
    }

    @Override
    protected void init() {
        pw = Math.min(380, width - 20);
        ph = Math.min(260, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listX = px + 10;
        listY = py + 52;
        listW = pw - 20;
        listH = ph - 52 - 34;

        if (creating) {
            int fx = px + 20, fw = pw - 40;
            nameBox = new EditBox(font, fx, py + 60, fw, 18, Component.translatable("closelook.field.name"));
            nameBox.setMaxLength(Investigation.MAX_NAME);
            nameBox.setValue(draftName);
            nameBox.setResponder(s -> draftName = s);
            addRenderableWidget(nameBox);
            descBox = new EditBox(font, fx, py + 104, fw, 18, Component.translatable("closelook.field.description"));
            descBox.setMaxLength(Investigation.MAX_DESCRIPTION);
            descBox.setValue(draftDesc);
            descBox.setResponder(s -> draftDesc = s);
            addRenderableWidget(descBox);
            setInitialFocus(nameBox);
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.create"), b -> submitCreate())
                    .bounds(fx, py + ph - 30, fw / 2 - 2, 20).build());
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> {
                creating = false;
                rebuildWidgets();
            }).bounds(fx + fw / 2 + 2, py + ph - 30, fw / 2 - 2, 20).build());
            return;
        }

        int tw = (pw - 24) / 2;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.tab.owned", data.owned().size()), b -> switchTab(0))
                .bounds(px + 10, py + 27, tw, 18).build()).active = tab != 0;
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.tab.shared", data.shared().size()), b -> switchTab(1))
                .bounds(px + 14 + tw, py + 27, tw, 18).build()).active = tab != 1;

        int bw = (pw - 28) / 3;
        Button create = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.new_investigation"), b -> {
            creating = true;
            rebuildWidgets();
        }).bounds(px + 10, py + ph - 28, bw, 20).build());
        create.active = data.used() < data.limit();
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.invites", data.pendingInvites()),
                b -> NetworkHandler.sendToServer(new C2SRequestInvites())).bounds(px + 14 + bw, py + ph - 28, bw, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + 18 + 2 * bw, py + ph - 28, bw, 20).build());
    }

    private void switchTab(int t) {
        tab = t;
        scroll = 0;
        rebuildWidgets();
    }

    private void submitCreate() {
        if (draftName.isBlank()) return;
        NetworkHandler.sendToServer(new C2SCreateInvestigation(draftName, draftDesc, data.context(), data.linkMode()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, title, px + 10, py + 8, CloseLookUi.PAPER, false);
        Component quota = Component.translatable("closelook.screen.select.quota", data.used(), data.limit());
        g.drawString(font, quota, px + pw - 10 - font.width(quota), py + 8, CloseLookUi.MUTED, false);

        if (creating) {
            g.fill(px + 10, py + 30, px + pw - 10, py + ph - 38, CloseLookUi.PAPER);
            g.drawString(font, Component.translatable("closelook.screen.create.title"), px + 20, py + 36, CloseLookUi.INK, false);
            g.drawString(font, Component.translatable("closelook.field.name"), px + 20, py + 50, CloseLookUi.INK_SOFT, false);
            g.drawString(font, Component.translatable("closelook.field.description"), px + 20, py + 94, CloseLookUi.INK_SOFT, false);
            g.drawString(font, Component.translatable("closelook.screen.create.hint"), px + 20, py + 130, CloseLookUi.INK_SOFT, false);
            super.render(g, mx, my, pt);
            return;
        }

        if (data.linkMode()) {
            Component hint = Component.translatable("closelook.screen.select.link_hint");
            g.drawString(font, hint, px + (pw - font.width(hint)) / 2, py + ph - 40, CloseLookUi.ACCENT, false);
        }

        List<InvestigationSummary> list = current();
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        if (list.isEmpty()) {
            Component empty = Component.translatable(tab == 0 ? "closelook.screen.select.empty_owned" : "closelook.screen.select.empty_shared");
            g.drawString(font, empty, listX + (listW - font.width(empty)) / 2, listY + 20, CloseLookUi.MUTED, false);
        }
        for (int i = 0; i < list.size(); i++) {
            int cy = listY + i * (CARD_H + CARD_GAP) - scroll;
            if (cy + CARD_H < listY || cy > listY + listH) continue;
            InvestigationSummary s = list.get(i);
            boolean hover = CloseLookUi.inside(mx, my, listX, cy, listW - 4, CARD_H) && my >= listY && my < listY + listH;
            CloseLookUi.paper(g, listX, cy, listW - 4, CARD_H, hover);
            String date = CloseLookUi.date(s.modifiedAt());
            int dateW = font.width(date);
            g.drawString(font, CloseLookUi.ellipsize(font, s.name(), listW - 24 - dateW), listX + 8, cy + 5, CloseLookUi.INK, false);
            g.drawString(font, date, listX + listW - 10 - dateW, cy + 5, CloseLookUi.INK_SOFT, false);
            Component meta = Component.translatable("closelook.screen.select.meta", s.ownerName(),
                    Component.translatable("closelook.role." + s.roleKey()), s.elementCount());
            g.drawString(font, meta, listX + 8, cy + 18, CloseLookUi.INK_SOFT, false);
            if (s.archived()) {
                Component arch = Component.translatable("closelook.label.archived");
                g.drawString(font, arch, listX + listW - 10 - font.width(arch), cy + 18, CloseLookUi.ACCENT, false);
            }
        }
        g.disableScissor();
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (creating || button != 0 || !CloseLookUi.inside(mx, my, listX, listY, listW, listH)) return false;
        List<InvestigationSummary> list = current();
        int index = (int) ((my - listY + scroll) / (CARD_H + CARD_GAP));
        int within = (int) ((my - listY + scroll) % (CARD_H + CARD_GAP));
        if (index < 0 || index >= list.size() || within >= CARD_H) return false;
        InvestigationSummary s = list.get(index);
        if (data.linkMode()) {
            NetworkHandler.sendToServer(new C2SLinkBlock(data.context(), s.id()));
        } else {
            NetworkHandler.sendToServer(new C2SOpenInvestigation(s.id(), data.context()));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (creating) return false;
        int content = current().size() * (CARD_H + CARD_GAP);
        int max = Math.max(0, content - listH);
        scroll = (int) Math.max(0, Math.min(max, scroll - delta * 16));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
