package br.com.closelook.client.question;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.core.QuestionService;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SQuestionOp;
import br.com.closelook.question.QuestionEnums;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Uma pergunta: enunciado, campo de resposta conforme o tipo, situação (resolvida, por quem, vencedor)
 * e as tentativas que o jogador pode ver. A administração vê também a configuração e o histórico.
 */
public class QuestionScreen extends Screen {
    private CompoundTag data;
    private final TreeSet<Integer> chosen = new TreeSet<>();
    private String typed = "";
    private int px, py, pw, ph, attemptScroll, statusY;

    public QuestionScreen(CompoundTag data) {
        super(Component.translatable("closelook.screen.question.title"));
        this.data = data;
    }

    public UUID questionId() {
        return data.getUUID("id");
    }

    private UUID investigation() {
        return data.getUUID("inv");
    }

    private AccessContext ctx() {
        return QuestionService.readCtx(data);
    }

    private QuestionEnums.Type type() {
        return QuestionEnums.Type.byName(data.getString("type"));
    }

    private List<String> options() {
        List<String> l = new ArrayList<>();
        ListTag t = data.getList("options", Tag.TAG_STRING);
        for (int i = 0; i < t.size(); i++) l.add(t.getString(i));
        return l;
    }

    private ListTag attempts() {
        return data.getList("attempts", Tag.TAG_COMPOUND);
    }

    public void update(CompoundTag d) {
        data = d;
        if (!d.getBoolean("canAnswer")) {
            chosen.clear();
            typed = "";
        }
        rebuildWidgets();
    }

    @Override
    protected void init() {
        pw = Math.min(440, width - 20);
        ph = Math.min(300, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int lw = pw / 2 - 15;
        boolean canAnswer = data.getBoolean("canAnswer");
        int y = py + 92;
        QuestionEnums.Type type = type();
        if (type.isChoice()) {
            List<String> opts = options();
            // Mais de quatro alternativas: duas colunas, para caber junto com a situação e o botão.
            int cols = opts.size() > 4 ? 2 : 1;
            int bw = cols == 2 ? (lw - 4) / 2 : lw;
            for (int i = 0; i < opts.size(); i++) {
                int idx = i;
                boolean on = chosen.contains(i);
                String mark = type == QuestionEnums.Type.SINGLE ? (on ? "◉ " : "○ ") : (on ? "☑ " : "☐ ");
                Button b = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(CloseLookUi.ellipsize(font, mark + opts.get(i), bw - 8)), x -> {
                    if (type == QuestionEnums.Type.SINGLE) chosen.clear();
                    if (!chosen.remove(idx)) chosen.add(idx);
                    rebuildWidgets();
                }).bounds(px + 10 + (i % cols) * (bw + 4), y + (i / cols) * 20, bw, 18).build());
                b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(opts.get(i))));
                b.active = canAnswer;
            }
            y += ((opts.size() + cols - 1) / cols) * 20;
        } else {
            EditBox box = new EditBox(font, px + 10, y, lw, 16, Component.translatable("closelook.question.your_answer"));
            box.setMaxLength(128);
            box.setValue(typed);
            box.setResponder(s -> typed = s);
            box.setEditable(canAnswer);
            addRenderableWidget(box);
            if (canAnswer) setInitialFocus(box);
            y += 20;
        }
        Button submit = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.answer"), b -> submit())
                .bounds(px + 10, y + 4, 90, 20).build());
        submit.active = canAnswer;
        statusY = Math.min(y + 30, py + ph - 52);

        int bx = px + 10;
        if (data.getBoolean("admin")) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.edit"), b ->
                    Minecraft.getInstance().setScreen(new QuestionEditScreen(this, investigation(), ctx(), questionId(), data.getCompound("config"))))
                    .bounds(bx, py + ph - 28, 70, 20).build());
            bx += 74;
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.remove"), b ->
                    Minecraft.getInstance().setScreen(new ConfirmScreen(ok -> {
                        if (ok) NetworkHandler.sendToServer(C2SQuestionOp.question(investigation(), ctx(), C2SQuestionOp.Op.DELETE, questionId()));
                        Minecraft.getInstance().setScreen(this);
                    }, Component.translatable("closelook.question.confirm_delete"), Component.literal(data.getString("text")))))
                    .bounds(bx, py + ph - 28, 70, 20).build());
            bx += 74;
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.back"), b ->
                NetworkHandler.sendToServer(C2SQuestionOp.list(investigation(), ctx()))).bounds(bx, py + ph - 28, 70, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px + pw - 78, py + ph - 28, 68, 20).build());
    }

    private void submit() {
        String answer;
        if (type().isChoice()) {
            if (chosen.isEmpty()) return;
            List<String> parts = new ArrayList<>();
            for (int i : chosen) parts.add(Integer.toString(i));
            answer = String.join(",", parts);
        } else {
            if (typed.isEmpty()) return;
            answer = typed;
        }
        NetworkHandler.sendToServer(C2SQuestionOp.submit(investigation(), ctx(), questionId(), answer));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == 257 || key == 335) && data.getBoolean("canAnswer") && !type().isChoice()) {
            submit();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        int max = Math.max(0, attempts().size() - 1);
        attemptScroll = Math.max(0, Math.min(max, attemptScroll - (int) Math.signum(delta)));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, CloseLookUi.ellipsize(font, data.getString("invName"), pw - 20), px + 10, py + 8, CloseLookUi.PAPER, false);
        int lw = pw / 2 - 15;
        // Enunciado
        CloseLookUi.paper(g, px + 10, py + 28, lw, 46, false);
        var lines = font.split(Component.literal(data.getString("text")), lw - 12);
        for (int i = 0; i < Math.min(4, lines.size()); i++) g.drawString(font, lines.get(i), px + 16, py + 32 + i * 10, CloseLookUi.INK, false);

        String meta = Component.translatable(type().translationKey()).getString() + " · "
                + Component.translatable(QuestionEnums.Mode.byName(data.getString("mode")).translationKey()).getString();
        g.drawString(font, CloseLookUi.ellipsize(font, meta, lw), px + 10, py + 79, CloseLookUi.MUTED, false);

        // Situação
        int sy = statusY;
        Component status;
        if (data.getBoolean("ownCorrect")) status = Component.translatable("closelook.question.status.correct");
        else if (data.getBoolean("solved")) status = Component.translatable("closelook.question.status.solved_by", data.getString("solvedBy"));
        else status = Component.translatable("closelook.question.status.open");
        g.drawString(font, status, px + 10, sy, data.getBoolean("solved") ? 0xFF7FC97F : CloseLookUi.LABEL, false);
        if (!data.getString("winner").isEmpty())
            g.drawString(font, Component.translatable("closelook.question.winner", data.getString("winner")), px + 10, sy + 11, 0xFFE0C060, false);

        // Coluna direita: tentativas visíveis e, para a administração, a configuração
        int rx = px + pw / 2 + 5, rw = pw / 2 - 15;
        int y = py + 28;
        if (data.getBoolean("admin") && data.contains("config")) {
            CloseLookUi.section(g, font, Component.translatable("closelook.question.config"), rx, y, rw);
            y += 14;
            for (String line : adminLines()) {
                g.drawString(font, CloseLookUi.ellipsize(font, line, rw), rx, y, CloseLookUi.LABEL, false);
                y += 10;
            }
            y += 4;
        }
        CloseLookUi.section(g, font, Component.translatable("closelook.question.attempts",
                Component.translatable(QuestionEnums.Visibility.byName(data.getString("visibility")).translationKey())), rx, y, rw);
        y += 14;
        ListTag at = attempts();
        if (at.isEmpty()) g.drawString(font, Component.translatable("closelook.question.no_attempts"), rx, y, CloseLookUi.MUTED, false);
        int bottom = py + ph - 34;
        for (int i = attemptScroll; i < at.size() && y + 20 <= bottom; i++) {
            CompoundTag a = at.getCompound(at.size() - 1 - i);
            int color = a.getBoolean("ok") ? 0xFF7FC97F : 0xFFD08070;
            String head = (a.getBoolean("ok") ? "✔ " : "✘ ") + a.getString("name") + " · " + CloseLookUi.date(a.getLong("time"));
            g.drawString(font, CloseLookUi.ellipsize(font, head, rw), rx, y, color, false);
            g.drawString(font, CloseLookUi.ellipsize(font, "  " + a.getString("answer"), rw), rx, y + 9, CloseLookUi.LABEL, false);
            y += 20;
        }
        super.render(g, mx, my, pt);
    }

    private List<String> adminLines() {
        CompoundTag c = data.getCompound("config");
        List<String> out = new ArrayList<>();
        QuestionEnums.Type t = QuestionEnums.Type.byName(c.getString("type"));
        if (t.isChoice()) {
            List<String> opts = options();
            List<String> correct = new ArrayList<>();
            for (int i : c.getIntArray("correct")) if (i < opts.size()) correct.add(opts.get(i));
            out.add(Component.translatable("closelook.question.correct_options", String.join("; ", correct)).getString());
        } else {
            ListTag a = c.getList("answers", Tag.TAG_STRING);
            List<String> answers = new ArrayList<>();
            for (int i = 0; i < a.size(); i++) answers.add("\"" + a.getString(i) + "\"");
            out.add(Component.translatable("closelook.question.accepted", String.join(", ", answers)).getString());
            List<String> flags = new ArrayList<>();
            flags.add(Component.translatable(c.getBoolean("case") ? "closelook.question.flag.case" : "closelook.question.flag.nocase").getString());
            if (c.getBoolean("trim")) flags.add(Component.translatable("closelook.question.flag.trim").getString());
            if (c.getBoolean("exact")) flags.add(Component.translatable("closelook.question.flag.exact").getString());
            out.add(String.join(" · ", flags));
        }
        if (!c.getString("team").isEmpty()) out.add(Component.translatable("closelook.question.team", c.getString("team")).getString());
        out.add(Component.translatable("closelook.question.created_by", data.getString("createdBy"), CloseLookUi.date(data.getLong("created"))).getString());
        out.add(Component.translatable("closelook.question.participants", data.getInt("participants")).getString());
        ListTag hist = data.getList("modeHistory", Tag.TAG_COMPOUND);
        for (int i = 0; i < hist.size(); i++) {
            CompoundTag h = hist.getCompound(i);
            out.add(Component.translatable("closelook.question.mode_changed",
                    Component.translatable(QuestionEnums.Mode.byName(h.getString("from")).translationKey()),
                    Component.translatable(QuestionEnums.Mode.byName(h.getString("to")).translationKey()),
                    h.getString("by"), CloseLookUi.date(h.getLong("t"))).getString());
        }
        return out;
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
