package br.com.closelook.client.question;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.core.QuestionManager;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SQuestionOp;
import br.com.closelook.question.Question;
import br.com.closelook.question.QuestionEnums;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Editor de pergunta (administração): enunciado, tipo, alternativas ou respostas aceitas, regras de
 * comparação, modalidade (nova pergunta sempre começa individual), equipe, privacidade e confirmação.
 */
public class QuestionEditScreen extends Screen {
    private static final String[] SOUNDS = {Question.DEFAULT_SOUND, "minecraft:entity.player.levelup", "minecraft:block.note_block.bell",
            "minecraft:block.amethyst_block.chime", "minecraft:entity.experience_orb.pickup", ""};
    private final Screen parent;
    private final UUID investigation;
    private final AccessContext ctx;
    @Nullable
    private final UUID questionId;
    private String text;
    private QuestionEnums.Type type;
    private final List<String> options = new ArrayList<>();
    private final TreeSet<Integer> correct = new TreeSet<>();
    private final List<String> answers = new ArrayList<>();
    private boolean caseSensitive, trimSpaces, exact;
    private QuestionEnums.Mode mode;
    private String team;
    private QuestionEnums.Visibility visibility;
    private String sound;
    private QuestionEnums.Effect effect;
    private String message;
    private MultiLineEditBox textBox;
    private boolean saving;
    private int waited;
    private int px, py, pw, ph;

    public QuestionEditScreen(Screen parent, UUID investigation, AccessContext ctx, @Nullable UUID questionId, CompoundTag config) {
        super(Component.translatable(questionId == null ? "closelook.screen.question_edit.new" : "closelook.screen.question_edit.edit"));
        this.parent = parent;
        this.investigation = investigation;
        this.ctx = ctx;
        this.questionId = questionId;
        Question q = new Question(UUID.randomUUID(), investigation);
        if (!config.isEmpty()) Question.readConfigInto(q, config);
        text = q.text;
        type = q.type;
        options.addAll(q.options);
        correct.addAll(q.correctOptions);
        answers.addAll(q.answers);
        caseSensitive = q.caseSensitive;
        trimSpaces = q.trimSpaces;
        exact = q.exact;
        mode = q.mode;
        team = q.team;
        visibility = q.visibility;
        sound = q.sound;
        effect = q.effect;
        message = q.message;
        while (options.size() < QuestionManager.MAX_OPTIONS) options.add("");
        while (answers.size() < QuestionManager.MAX_ANSWERS) answers.add("");
    }

    public UUID investigation() {
        return investigation;
    }

    /** Salvou e espera a resposta do servidor (só então a tela da pergunta substitui o editor). */
    public boolean saving() {
        return saving;
    }

    private static <E extends Enum<E>> E next(E e) {
        E[] all = e.getDeclaringClass().getEnumConstants();
        return all[(e.ordinal() + 1) % all.length];
    }

    private Button toggle(String key, boolean on, int x, int y, int w, Runnable flip) {
        return addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal((on ? "☑ " : "☐ ") + Component.translatable(key).getString()), b -> {
            flip.run();
            rebuildWidgets();
        }).bounds(x, y, w, 18).build());
    }

    private Button cycle(Component label, int x, int y, int w, Runnable step) {
        return addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(label, b -> {
            step.run();
            rebuildWidgets();
        }).bounds(x, y, w, 18).build());
    }

    @Override
    protected void init() {
        if (textBox != null) text = textBox.getValue();
        pw = Math.min(460, width - 10);
        ph = Math.min(310, height - 10);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int lw = pw / 2 - 12, lx = px + 8;
        int rx = px + pw / 2 + 4, rw = pw / 2 - 12;

        textBox = new MultiLineEditBox(font, lx, py + 38, lw, 40, Component.translatable("closelook.question.text"),
                Component.translatable("closelook.question.text"));
        textBox.setCharacterLimit(QuestionManager.MAX_TEXT);
        textBox.setValue(text);
        addRenderableWidget(textBox);
        cycle(Component.translatable("closelook.question.field.type", Component.translatable(type.translationKey())), lx, py + 92, lw, () -> {
            type = next(type);
            if (type == QuestionEnums.Type.CODE && answers.stream().allMatch(String::isEmpty)) exact = true;
        });

        // O contador de letras fica embaixo da caixa da pergunta: o botão do tipo desce para não ficar por cima dele.
        int y = py + 124;
        int rowH = 19;
        int rows = Math.min(QuestionManager.MAX_OPTIONS, Math.max(2, (py + ph - 34 - y) / rowH));
        if (type.isChoice()) {
            for (int i = 0; i < rows; i++) {
                int idx = i;
                EditBox box = new EditBox(font, lx + 22, y + i * rowH, lw - 22, 16, Component.translatable("closelook.question.option"));
                box.setMaxLength(QuestionManager.MAX_OPTION);
                box.setValue(options.get(i));
                box.setResponder(s -> options.set(idx, s));
                addRenderableWidget(box);
                addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal(correct.contains(i) ? "✔" : "✘"), b -> {
                    if (type == QuestionEnums.Type.SINGLE) correct.clear();
                    if (!correct.remove(idx)) correct.add(idx);
                    rebuildWidgets();
                }).bounds(lx, y + i * rowH, 20, 16).build());
            }
        } else {
            for (int i = 0; i < rows; i++) {
                int idx = i;
                EditBox box = new EditBox(font, lx, y + i * rowH, lw, 16, Component.translatable("closelook.question.answer"));
                box.setMaxLength(QuestionManager.MAX_ANSWER);
                box.setValue(answers.get(i));
                box.setResponder(s -> answers.set(idx, s));
                addRenderableWidget(box);
            }
        }

        int ry = py + 28;
        if (!type.isChoice()) {
            toggle("closelook.question.flag.case", caseSensitive, rx, ry, rw, () -> caseSensitive = !caseSensitive);
            toggle("closelook.question.flag.trim", trimSpaces, rx, ry + 20, rw, () -> trimSpaces = !trimSpaces);
            toggle("closelook.question.flag.exact", exact, rx, ry + 40, rw, () -> exact = !exact);
        }
        ry += 62;
        Button modeBtn = cycle(Component.translatable("closelook.question.field.mode", Component.translatable(mode.translationKey())),
                rx, ry, rw, () -> mode = next(mode));
        if (questionId == null) {
            modeBtn.active = false;
            modeBtn.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("closelook.question.new_is_individual")));
        }
        cycle(Component.translatable("closelook.question.field.visibility", Component.translatable(visibility.translationKey())),
                rx, ry + 20, rw, () -> visibility = next(visibility));
        EditBox teamBox = new EditBox(font, rx, ry + 52, rw, 16, Component.translatable("closelook.question.field.team"));
        teamBox.setMaxLength(QuestionManager.MAX_TEAM);
        teamBox.setValue(team);
        teamBox.setResponder(s -> team = s);
        addRenderableWidget(teamBox);
        EditBox soundBox = new EditBox(font, rx, ry + 84, rw - 22, 16, Component.translatable("closelook.question.field.sound"));
        soundBox.setMaxLength(96);
        soundBox.setValue(sound);
        soundBox.setResponder(s -> sound = s);
        addRenderableWidget(soundBox);
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal("↻"), b -> {
            int i = 0;
            while (i < SOUNDS.length && !SOUNDS[i].equals(sound)) i++;
            sound = SOUNDS[(i + 1) % SOUNDS.length];
            rebuildWidgets();
        }).bounds(rx + rw - 20, ry + 84, 20, 16).build());
        cycle(Component.translatable("closelook.question.field.effect", Component.translatable(effect.translationKey())),
                rx, ry + 104, rw, () -> effect = next(effect));
        EditBox msgBox = new EditBox(font, rx, ry + 136, rw, 16, Component.translatable("closelook.question.field.message"));
        msgBox.setMaxLength(QuestionManager.MAX_MESSAGE);
        msgBox.setValue(message);
        msgBox.setResponder(s -> message = s);
        addRenderableWidget(msgBox);

        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.save"), b -> save())
                .bounds(px + pw - 172, py + ph - 26, 80, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + pw - 88, py + ph - 26, 80, 20).build());
    }

    private CompoundTag config() {
        CompoundTag t = new CompoundTag();
        t.putString("text", textBox.getValue());
        t.putString("type", type.name());
        ListTag o = new ListTag();
        options.forEach(s -> o.add(StringTag.valueOf(s)));
        t.put("options", o);
        t.put("correct", new IntArrayTag(correct.stream().mapToInt(Integer::intValue).toArray()));
        ListTag a = new ListTag();
        answers.forEach(s -> a.add(StringTag.valueOf(s)));
        t.put("answers", a);
        t.putBoolean("case", caseSensitive);
        t.putBoolean("trim", trimSpaces);
        t.putBoolean("exact", exact);
        t.putString("mode", mode.name());
        t.putString("team", team);
        t.putString("visibility", visibility.name());
        t.putString("sound", sound);
        t.putString("effect", effect.name());
        t.putString("message", message);
        return t;
    }

    @Override
    public void tick() {
        // Sem resposta (configuração recusada): depois de alguns segundos volta a ignorar atualizações.
        if (saving && ++waited > 60) {
            saving = false;
            waited = 0;
        }
    }

    private void save() {
        saving = true;
        waited = 0;
        NetworkHandler.sendToServer(C2SQuestionOp.save(investigation, ctx, questionId, config()));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 8, py + 8, CloseLookUi.PAPER, false);
        int lx = px + 8, rx = px + pw / 2 + 4;
        g.drawString(font, Component.translatable("closelook.question.text"), lx, py + 28, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable(type.isChoice() ? "closelook.question.options_hint" : "closelook.question.answers_hint"),
                lx, py + 114, CloseLookUi.MUTED, false);
        int ry = py + 90;
        g.drawString(font, Component.translatable("closelook.question.field.team"), rx, ry + 42, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.question.field.sound"), rx, ry + 74, CloseLookUi.LABEL, false);
        g.drawString(font, Component.translatable("closelook.question.field.message"), rx, ry + 126, CloseLookUi.LABEL, false);
        if (type.isChoice())
            g.drawString(font, Component.translatable("closelook.question.choice_rules"), rx, py + 30, CloseLookUi.MUTED, false);
        super.render(g, mx, my, pt);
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
