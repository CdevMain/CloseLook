package br.com.closelook.client.world;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SWorldDocOp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Papéis de uma pilha, de cima para baixo. Ler abre o documento; Retirar aparece para quem colocou o
 * papel ou é dono do documento (a administração retira pelo próprio leitor). Fecha se a pilha sumir.
 */
public class PileScreen extends Screen implements BoardChild {
    private static final int ROW = 22;
    private static PileScreen active;
    private final DocumentPileEntity pile;
    private List<CompoundTag> sheets;
    private int px, py, pw, ph, scroll;

    private PileScreen(DocumentPileEntity pile) {
        super(Component.translatable("closelook.screen.pile.title"));
        this.pile = pile;
        this.sheets = topFirst(pile.display());
    }

    public static void open(DocumentPileEntity pile) {
        active = new PileScreen(pile);
        Minecraft.getInstance().setScreen(active);
    }

    public static PileScreen active(UUID entity) {
        return active != null && active.pile.getUUID().equals(entity) ? active : null;
    }

    public static void forget() {
        active = null;
    }

    @Override
    public BoardScreen board() {
        return null;
    }

    private static List<CompoundTag> topFirst(List<CompoundTag> l) {
        List<CompoundTag> out = new ArrayList<>(l);
        java.util.Collections.reverse(out);
        return out;
    }

    private int rows() {
        return Math.max(1, (ph - 64) / ROW);
    }

    private boolean mayTake(CompoundTag s) {
        UUID me = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
        return me != null && ((s.hasUUID("placer") && me.equals(s.getUUID("placer"))) || (s.hasUUID("owner") && me.equals(s.getUUID("owner"))));
    }

    @Override
    protected void init() {
        pw = Math.min(300, width - 20);
        ph = Math.min(240, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        scroll = Math.max(0, Math.min(scroll, sheets.size() - rows()));
        for (int i = 0; i < rows() && scroll + i < sheets.size(); i++) {
            CompoundTag s = sheets.get(scroll + i);
            UUID doc = s.getUUID("doc");
            int y = py + 32 + i * ROW;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.read"), b ->
                    NetworkHandler.sendToServer(new C2SWorldDocOp(pile.getUUID(), doc, C2SWorldDocOp.Op.OPEN)))
                    .bounds(px + pw - 112, y + 1, 48, 18).build());
            if (mayTake(s))
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.take_out"), b ->
                        NetworkHandler.sendToServer(new C2SWorldDocOp(pile.getUUID(), doc, C2SWorldDocOp.Op.TAKE)))
                        .bounds(px + pw - 60, y + 1, 50, 18).build());
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 78, py + ph - 26, 68, 20).build());
    }

    @Override
    public void tick() {
        var player = Minecraft.getInstance().player;
        if (pile.isRemoved() || player == null || player.distanceToSqr(pile) > 64) {
            onClose();
            return;
        }
        List<CompoundTag> now = topFirst(pile.display());
        if (!now.equals(sheets)) {
            sheets = now;
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, sheets.size() - rows());
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(delta)));
        if (next != scroll) {
            scroll = next;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        String count = sheets.size() + "/" + br.com.closelook.core.WorldDocuments.MAX_PILE;
        g.drawString(font, count, px + pw - 10 - font.width(count), py + 8, CloseLookUi.MUTED, false);
        for (int i = 0; i < rows() && scroll + i < sheets.size(); i++) {
            CompoundTag s = sheets.get(scroll + i);
            int y = py + 32 + i * ROW;
            CloseLookUi.paper(g, px + 10, y, pw - 20, ROW - 3, false);
            DocumentType t = PaperRender.type(s);
            g.renderItem(DocumentItem.iconStack(t), px + 15, y + 1);
            int tw = pw - 160;
            g.drawString(font, CloseLookUi.ellipsize(font, s.getString("title"), tw), px + 34, y + 1, CloseLookUi.INK, false);
            g.drawString(font, CloseLookUi.ellipsize(font, Component.translatable(t.translationKey()).getString(), tw), px + 34, y + 10,
                    CloseLookUi.INK_SOFT, false);
        }
        g.drawString(font, Component.translatable("closelook.world.pile_hint"), px + 10, py + ph - 20, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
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
