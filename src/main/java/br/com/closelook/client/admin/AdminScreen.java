package br.com.closelook.client.admin;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.core.AdminService;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SAdminOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Painel da DM. A tela só desenha o que o servidor manda (linhas, detalhes, ações) e devolve os pedidos;
 * todas as regras e permissões ficam no servidor.
 */
public class AdminScreen extends Screen implements BoardChild {
    private static final int ROW = 22, TAB_H = 18;
    /** Altura das abas, em uma ou duas linhas. */
    private int tabsH = TAB_H;
    /** Abas de objetos/documentos mostram cards (ícone ou foto, nome e estado) em vez de linhas. */
    private static final int CARD_W = 68, CARD_H = 62;
    private static AdminScreen active;
    private CompoundTag data;
    private AdminService.Tab tab;
    private String query;
    private int listScroll, detailScroll;
    private int px, py, pw, ph, listW;
    private int actionsTop;
    private EditBox search;

    public AdminScreen(CompoundTag data) {
        super(Component.translatable("closelook.screen.admin.title"));
        active = this;
        accept(data);
    }

    private void accept(CompoundTag d) {
        AdminService.Tab next;
        try {
            next = AdminService.Tab.valueOf(d.getString("tab"));
        } catch (IllegalArgumentException e) {
            next = AdminService.Tab.DASHBOARD;
        }
        if (next != tab) {
            listScroll = 0;
            detailScroll = 0;
        }
        if (!d.getString("sel").equals(data == null ? "" : data.getString("sel"))) detailScroll = 0;
        tab = next;
        data = d;
        query = d.getString("query");
    }

    /** Dados do servidor: atualiza o painel aberto ou abre um novo (resposta ao comando /closelook admin). */
    public static void receive(CompoundTag d) {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = mc.screen;
        if (screen instanceof AdminScreen a) {
            a.accept(d);
            a.rebuildWidgets();
        } else if (active != null && (screen instanceof AdminInputScreen || screen instanceof ConfirmScreen)) {
            active.accept(d);
        } else if (screen == null || screen instanceof ChatScreen) {
            mc.setScreen(new AdminScreen(d));
        } else if (active != null) {
            active.accept(d);
        }
    }

    public static AdminScreen active() {
        return active;
    }

    public static void forget() {
        active = null;
    }

    @Override
    public BoardScreen board() {
        return null;
    }

    private String selected() {
        return data.getString("sel");
    }

    private void send(String op, String target, String value) {
        NetworkHandler.sendToServer(new C2SAdminOp(tab, op, target == null ? "" : target, value == null ? "" : value,
                query == null ? "" : query));
    }

    private void switchTab(AdminService.Tab t) {
        NetworkHandler.sendToServer(new C2SAdminOp(t, "select", "", "", ""));
    }

    private ListTag rows() {
        return data.getList("rows", Tag.TAG_COMPOUND);
    }

    private boolean cards() {
        return tab == AdminService.Tab.LORE || tab == AdminService.Tab.DOCUMENTS;
    }

    private int cols() {
        return cards() ? Math.max(1, (listW - 6) / CARD_W) : 1;
    }

    /** Quantos itens cabem na lista visível (linhas, ou cards em grade). */
    private int visibleRows() {
        int area = py + ph - 8 - (py + tabsH + 34);
        return cards() ? Math.max(1, area / CARD_H) * cols() : Math.max(1, area / ROW);
    }

    private static Component comp(String json) {
        try {
            Component c = Component.Serializer.fromJson(json);
            return c == null ? Component.empty() : c;
        } catch (RuntimeException e) {
            return Component.literal(json);
        }
    }

    @Override
    protected void init() {
        pw = Math.min(width - 10, 620);
        ph = Math.min(height - 10, 380);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listW = Math.min(220, pw * 2 / 5);

        AdminService.Tab[] tabs = java.util.Arrays.stream(AdminService.Tab.values()).filter(AdminService.Tab::shown).toArray(AdminService.Tab[]::new);
        // Abas com largura proporcional ao nome: os nomes compridos ("Investigações") não ficam cortados.
        int[] tw = new int[tabs.length];
        int total = 0;
        for (int i = 0; i < tabs.length; i++) total += tw[i] = font.width(Component.translatable("closelook.admin.tab." + tabs[i].name().toLowerCase())) + 12;
        // Não coube numa linha: duas, com a metade das larguras em cada.
        int rows = total + 2 * tabs.length > pw - 8 ? 2 : 1, from = 0;
        for (int row = 0; row < rows; row++) {
            int to = from, used = 0;
            while (to < tabs.length && (row == rows - 1 || used + tw[to] / 2 <= total / 2)) used += tw[to++];
            int n = Math.max(1, to - from), spare = Math.max(0, pw - 8 - used - 2 * n);
            int tx = px + 4;
            for (int i = from; i < to; i++) {
                AdminService.Tab t = tabs[i];
                int w = tw[i] + spare / n;
                Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.admin.tab." + t.name().toLowerCase()),
                        x -> switchTab(t)).bounds(tx, py + 4 + row * (TAB_H + 2), w, TAB_H).build());
                tx += w + 2;
                b.active = t != tab;
            }
            from = to;
        }
        tabsH = rows * (TAB_H + 2) - 2;

        int ly = py + tabsH + 10;
        if (tab != AdminService.Tab.DASHBOARD) {
            search = new EditBox(font, px + 6, ly, listW - 30, 16, Component.translatable("closelook.admin.search"));
            search.setMaxLength(64);
            search.setValue(query == null ? "" : query);
            search.setHint(Component.translatable(tab == AdminService.Tab.TOOLS ? "closelook.admin.search_global" : "closelook.admin.search"));
            addRenderableWidget(search);
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("⌕"), b -> runSearch()).bounds(px + listW - 22, ly, 18, 16).build());
        }

        // Ações (rodapé da área de detalhes)
        int rx = px + listW + 8, rw = pw - listW - 14;
        ListTag actions = data.getList("actions", Tag.TAG_COMPOUND);
        List<Button> buttons = new ArrayList<>();
        for (int i = 0; i < actions.size(); i++) {
            CompoundTag a = actions.getCompound(i);
            Component label = comp(a.getString("l"));
            int w = Math.min(rw, Math.max(60, font.width(label) + 12));
            buttons.add(br.com.closelook.client.screen.CloseLookButton.builder(label, b -> act(a)).bounds(0, 0, w, 18).build());
        }
        // Distribui em linhas, de baixo para cima
        List<List<Button>> lines = new ArrayList<>();
        List<Button> cur = new ArrayList<>();
        int used = 0;
        for (Button b : buttons) {
            if (!cur.isEmpty() && used + b.getWidth() > rw) {
                lines.add(cur);
                cur = new ArrayList<>();
                used = 0;
            }
            cur.add(b);
            used += b.getWidth() + 3;
        }
        if (!cur.isEmpty()) lines.add(cur);
        actionsTop = py + ph - 6 - lines.size() * 21;
        for (int li = 0; li < lines.size(); li++) {
            int x = rx;
            for (Button b : lines.get(li)) {
                b.setX(x);
                b.setY(actionsTop + li * 21);
                addRenderableWidget(b);
                x += b.getWidth() + 3;
            }
        }
    }

    private void runSearch() {
        query = search == null ? "" : search.getValue();
        listScroll = 0;
        send("search", selected(), "");
    }

    private void act(CompoundTag a) {
        String op = a.getString("op"), kind = a.getString("k");
        Component label = comp(a.getString("l"));
        String target = selected();
        switch (kind) {
            case "text", "multiline" -> Minecraft.getInstance().setScreen(new AdminInputScreen(this, label, a.getString("v"),
                    kind.equals("multiline"), v -> send(op, target, v)));
            case "confirm" -> Minecraft.getInstance().setScreen(new ConfirmScreen(ok -> {
                Minecraft.getInstance().setScreen(this);
                if (ok) send(op, target, a.getString("v"));
            }, label, comp(a.getString("c"))));
            default -> send(op, target, a.getString("v"));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (search != null && search.isFocused() && (key == 257 || key == 335)) {
            runSearch();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private int rowAt(double mx, double my) {
        int top = py + tabsH + 32;
        if (mx < px + 6 || mx >= px + listW || my < top) return -1;
        if (cards()) {
            int c = (int) ((mx - px - 6) / CARD_W), r = (int) ((my - top) / CARD_H);
            if (c >= cols()) return -1;
            int i = r * cols() + c;
            if (i >= visibleRows()) return -1;
            int idx = listScroll + i;
            return idx < rows().size() ? idx : -1;
        }
        int i = (int) ((my - top) / ROW);
        if (i >= visibleRows()) return -1;
        int idx = listScroll + i;
        return idx < rows().size() ? idx : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int idx = rowAt(mx, my);
        if (idx >= 0 && button == 0) {
            send("select", rows().getCompound(idx).getString("id"), "");
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (mx < px + listW) {
            int step = cols();
            int max = Math.max(0, rows().size() - visibleRows());
            max = (max + step - 1) / step * step;
            listScroll = Math.max(0, Math.min(max, listScroll - (int) Math.signum(delta) * step));
        } else {
            detailScroll = Math.max(0, detailScroll - (int) Math.signum(delta) * 3);
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        // Com duas fileiras de abas, a faixa de cima da pasta desce junto (o traço vermelho fica embaixo das duas).
        int extra = tabsH - TAB_H;
        if (extra > 0) CloseLookUi.folder(g, px, py, pw, 60);
        CloseLookUi.folder(g, px, py + extra, pw, ph - extra);

        // Lista
        if (tab != AdminService.Tab.DASHBOARD) {
            ListTag rows = rows();
            int top = py + tabsH + 32;
            int vis = visibleRows();
            String sel = selected();
            for (int i = 0; cards() && i < vis && listScroll + i < rows.size(); i++) {
                CompoundTag r = rows.getCompound(listScroll + i);
                int x = px + 6 + (i % cols()) * CARD_W, y = top + (i / cols()) * CARD_H;
                boolean isSel = r.getString("id").equals(sel) || sel.startsWith(r.getString("id") + "#");
                renderCard(g, r, x, y, CARD_W - 4, CARD_H - 4, isSel, CloseLookUi.inside(mx, my, x, y, CARD_W - 4, CARD_H - 4));
            }
            for (int i = 0; !cards() && i < vis && listScroll + i < rows.size(); i++) {
                CompoundTag r = rows.getCompound(listScroll + i);
                int y = top + i * ROW;
                boolean isSel = r.getString("id").equals(sel) || sel.startsWith(r.getString("id") + "#");
                boolean hover = CloseLookUi.inside(mx, my, px + 6, y, listW - 6, ROW - 3);
                CloseLookUi.paper(g, px + 6, y, listW - 6, ROW - 3, hover || isSel);
                if (isSel) g.fill(px + 6, y, px + 9, y + ROW - 3, CloseLookUi.INK);
                g.drawString(font, CloseLookUi.ellipsize(font, comp(r.getString("l")).getString(), listW - 18), px + 12, y + 2, CloseLookUi.INK, false);
                g.drawString(font, CloseLookUi.ellipsize(font, comp(r.getString("s")).getString(), listW - 18), px + 12, y + 11, CloseLookUi.INK_SOFT, false);
            }
            int total = data.getInt("total");
            if (rows.isEmpty())
                g.drawString(font, Component.translatable("closelook.admin.empty"), px + 8, top + 2, CloseLookUi.MUTED, false);
            else if (total > rows.size())
                g.drawString(font, Component.translatable("closelook.admin.more", rows.size(), total), px + 8, py + ph - 12, CloseLookUi.MUTED, false);
        }

        // Detalhes
        int rx = tab == AdminService.Tab.DASHBOARD ? px + 8 : px + listW + 8;
        int rw = px + pw - 8 - rx;
        int top = py + tabsH + 12, bottom = actionsTop - 4;
        List<FormattedCharSequence> lines = new ArrayList<>();
        ListTag detail = data.getList("detail", Tag.TAG_STRING);
        for (int i = 0; i < detail.size(); i++) {
            Component c = comp(detail.getString(i));
            List<FormattedCharSequence> split = font.split(c, rw);
            if (split.isEmpty()) lines.add(FormattedCharSequence.EMPTY);
            else lines.addAll(split);
        }
        int maxLines = Math.max(1, (bottom - top) / 10);
        detailScroll = Math.max(0, Math.min(detailScroll, Math.max(0, lines.size() - maxLines)));
        g.enableScissor(rx, top - 2, rx + rw, bottom); // folga para o acento das maiúsculas
        for (int i = 0; i < maxLines && detailScroll + i < lines.size(); i++)
            g.drawString(font, lines.get(detailScroll + i), rx, top + i * 10, i == 0 && detailScroll == 0 ? CloseLookUi.PAPER : CloseLookUi.LABEL, false);
        g.disableScissor();
        if (lines.size() > maxLines)
            g.drawString(font, "↕", px + pw - 14, top, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
    }

    /** Card: foto (se houver) ou ícone do item/documento, nome e linha de estado; destruído ganha contorno vermelho. */
    private void renderCard(GuiGraphics g, CompoundTag r, int x, int y, int w, int h, boolean sel, boolean hover) {
        boolean destroyed = r.getString("st").equals("destroyed");
        CloseLookUi.paper(g, x, y, w, h, hover || sel);
        int pic = h - 24;
        String img = r.getString("img");
        boolean drawn = false;
        if (!img.isEmpty()) {
            var e = br.com.closelook.client.document.ClientImages.get(img, null);
            if (e.state == br.com.closelook.client.document.ClientImages.State.READY && e.texture != null) {
                float k = Math.min((w - 6) / (float) e.width, pic / (float) e.height);
                int iw = Math.max(1, Math.round(e.width * k)), ih = Math.max(1, Math.round(e.height * k));
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.blit(e.texture, x + (w - iw) / 2, y + 3 + (pic - ih) / 2, iw, ih, 0, 0, e.width, e.height, e.width, e.height);
                drawn = true;
            }
        }
        if (!drawn) {
            net.minecraft.world.item.ItemStack icon = net.minecraft.world.item.ItemStack.EMPTY;
            String dt = r.getString("dt");
            if (!dt.isEmpty()) icon = br.com.closelook.item.DocumentItem.iconStack(br.com.closelook.document.DocumentType.byName(dt));
            else if (!r.getString("icon").isEmpty()) {
                var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(net.minecraft.resources.ResourceLocation.tryParse(r.getString("icon")));
                if (item != null) icon = new net.minecraft.world.item.ItemStack(item);
            }
            if (!icon.isEmpty()) {
                g.pose().pushPose();
                g.pose().translate(x + w / 2f, y + 3 + pic / 2f, 0);
                g.pose().scale(2f, 2f, 1f);
                g.renderItem(icon, -8, -8);
                g.pose().popPose();
            }
        }
        g.drawString(font, CloseLookUi.ellipsize(font, comp(r.getString("l")).getString(), w - 4), x + 2, y + h - 20, CloseLookUi.INK, false);
        Component sub = comp(r.getString("s"));
        g.pose().pushPose();
        g.pose().translate(x + 2, y + h - 10, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, CloseLookUi.ellipsize(font, sub.getString(), (int) ((w - 4) / 0.75f)), 0, 0,
                destroyed ? 0xFFB02020 : CloseLookUi.INK_SOFT, false);
        g.pose().popPose();
        if (destroyed) {
            int c = 0xFFD02828;
            g.fill(x - 1, y - 1, x + w + 1, y + 1, c);
            g.fill(x - 1, y + h - 1, x + w + 1, y + h + 1, c);
            g.fill(x - 1, y, x + 1, y + h, c);
            g.fill(x + w - 1, y, x + w + 1, y + h, c);
        } else if (sel) {
            g.fill(x, y, x + 3, y + h, CloseLookUi.INK);
        }
    }

    @Override
    public void onClose() {
        active = null;
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
