package br.com.closelook.client.question;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.core.QuestionService;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SOpenInvestigation;
import br.com.closelook.network.packets.C2SQuestionOp;
import br.com.closelook.question.QuestionEnums;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** Perguntas de uma investigação com a situação do jogador; a administração cria novas por aqui. */
public class QuestionListScreen extends Screen {
    private static final int ROW = 24;
    private CompoundTag data;
    private int px, py, pw, ph, scroll;

    public QuestionListScreen(CompoundTag data) {
        super(Component.translatable("closelook.screen.questions.title", data.getString("invName")));
        this.data = data;
    }

    public UUID investigation() {
        return data.getUUID("inv");
    }

    private AccessContext ctx() {
        return QuestionService.readCtx(data);
    }

    private ListTag lines() {
        return data.getList("lines", Tag.TAG_COMPOUND);
    }

    public void update(CompoundTag d) {
        data = d;
        rebuildWidgets();
    }

    private int rows() {
        return Math.max(1, (ph - 70) / ROW);
    }

    @Override
    protected void init() {
        pw = Math.min(380, width - 20);
        ph = Math.min(260, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        scroll = Math.max(0, Math.min(scroll, lines().size() - rows()));
        for (int i = 0; i < rows() && scroll + i < lines().size(); i++) {
            CompoundTag l = lines().getCompound(scroll + i);
            UUID id = l.getUUID("id");
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.open"), b ->
                    NetworkHandler.sendToServer(C2SQuestionOp.question(investigation(), ctx(), C2SQuestionOp.Op.OPEN, id)))
                    .bounds(px + pw - 66, py + 34 + i * ROW, 56, 18).build());
        }
        int bx = px + 10;
        if (data.getBoolean("admin")) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.new_question"), b ->
                    Minecraft.getInstance().setScreen(new QuestionEditScreen(this, investigation(), ctx(), null, new CompoundTag())))
                    .bounds(bx, py + ph - 28, 110, 20).build());
            bx += 114;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b -> {
            NetworkHandler.sendToServer(new C2SQuestionOp(investigation(), ctx(), C2SQuestionOp.Op.CLOSE, new CompoundTag()));
            NetworkHandler.sendToServer(new C2SOpenInvestigation(investigation(), ctx()));
        }).bounds(bx, py + ph - 28, 80, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 78, py + ph - 28, 68, 20).build());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, lines().size() - rows());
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
        g.drawString(font, CloseLookUi.ellipsize(font, getTitle().getString(), pw - 20), px + 10, py + 8, CloseLookUi.PAPER, false);
        if (lines().isEmpty())
            g.drawString(font, Component.translatable("closelook.question.none"), px + 12, py + 36, CloseLookUi.MUTED, false);
        for (int i = 0; i < rows() && scroll + i < lines().size(); i++) {
            CompoundTag l = lines().getCompound(scroll + i);
            int y = py + 32 + i * ROW;
            CloseLookUi.paper(g, px + 10, y, pw - 20, ROW - 3, false);
            String state = l.getString("state");
            int color = state.equals("SOLVED") ? 0xFF3C7A3C : state.equals("WRONG") ? CloseLookUi.ACCENT : CloseLookUi.INK_SOFT;
            g.fill(px + 10, y, px + 13, y + ROW - 3, color);
            int tw = pw - 90;
            g.drawString(font, CloseLookUi.ellipsize(font, l.getString("text"), tw), px + 16, y + 2, CloseLookUi.INK, false);
            String meta = Component.translatable(QuestionEnums.Type.byName(l.getString("type")).translationKey()).getString() + " · "
                    + Component.translatable(QuestionEnums.Mode.byName(l.getString("mode")).translationKey()).getString() + " · "
                    + Component.translatable("closelook.question.state." + state.toLowerCase()).getString();
            if (!l.getString("winner").isEmpty())
                meta += " · " + Component.translatable("closelook.question.winner", l.getString("winner")).getString();
            if (l.contains("total")) meta += " · " + Component.translatable("closelook.question.total", l.getInt("total")).getString();
            g.drawString(font, CloseLookUi.ellipsize(font, meta, tw), px + 16, y + 11, CloseLookUi.INK_SOFT, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public void onClose() {
        NetworkHandler.sendToServer(new C2SQuestionOp(investigation(), ctx(), C2SQuestionOp.Op.CLOSE, new CompoundTag()));
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
