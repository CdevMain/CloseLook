package br.com.closelook.client.screen;

import br.com.closelook.board.BoardRules;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.board.ColorSwatches;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.network.packets.C2SBoardOp;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * Criação de notas e edição de elementos do quadro: título, texto e cor (notas), categoria,
 * rotação e escala. Campos sem permissão ficam somente leitura.
 */
public class ElementEditScreen extends Screen implements InvestigationScreen, BoardChild {
    private final BoardScreen board;
    private final UUID elementId;
    private final float createX, createY;
    private final UUID linkTo;
    private final boolean creating;
    private final int baseVersion;

    private String title, text, category;
    private int color;
    private float rotation, scale;
    private EditBox titleBox, categoryBox;
    private MultiLineEditBox textBox;
    private ColorSwatches swatches;
    private int px, py, pw, ph;

    private ElementEditScreen(BoardScreen board, InvestigationElement e, float x, float y, UUID linkTo) {
        super(Component.translatable(e == null ? "closelook.screen.element.new_note" : "closelook.screen.element.title"));
        this.board = board;
        this.creating = e == null;
        this.elementId = e == null ? null : e.id();
        this.createX = x;
        this.createY = y;
        this.linkTo = linkTo;
        this.baseVersion = e == null ? 0 : e.version();
        this.title = e == null ? "" : e.title();
        this.text = e == null ? "" : BoardRules.noteText(e);
        this.category = e == null ? "" : e.category();
        this.color = e == null ? BoardRules.DEFAULT_NOTE_COLOR : BoardRules.noteColor(e);
        this.rotation = e == null ? 0 : e.rotation();
        this.scale = e == null ? 1 : e.scale();
    }

    public static ElementEditScreen createNote(BoardScreen board, float x, float y, UUID linkTo) {
        return new ElementEditScreen(board, null, x, y, linkTo);
    }

    public static ElementEditScreen edit(BoardScreen board, InvestigationElement e) {
        return new ElementEditScreen(board, e, 0, 0, null);
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    public UUID investigationId() {
        return board.investigationId();
    }

    private InvestigationElement element() {
        return elementId == null ? null : board.model().elements.get(elementId);
    }

    private boolean isNote() {
        return creating || element().type() == ElementType.NOTE;
    }

    private boolean canEditContent() {
        return creating ? board.can(InvestigationPermission.CREATE_NOTES) : board.can(InvestigationPermission.EDIT_ELEMENTS);
    }

    private boolean canTransform() {
        return !creating && board.can(InvestigationPermission.MOVE_ELEMENTS);
    }

    @Override
    public void tick() {
        // O elemento foi removido por outro participante enquanto o diálogo estava aberto.
        if (!creating && element() == null) Minecraft.getInstance().setScreen(board);
    }

    @Override
    protected void init() {
        if (!creating && element() == null) return;
        pw = Math.min(360, width - 20);
        ph = Math.min(isNote() ? 270 : 222, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int x = px + 12, w = pw - 24;
        int y = py + 40;
        boolean editable = canEditContent();

        titleBox = new EditBox(font, x, y, w, 16, Component.translatable("closelook.field.title"));
        titleBox.setMaxLength(BoardRules.MAX_TITLE);
        titleBox.setValue(title);
        titleBox.setResponder(s -> title = s);
        titleBox.setEditable(editable && (creating || BoardRules.documentId(element()) == null));
        addRenderableWidget(titleBox);
        y += 30;
        // Mesma altura do bloco do item desenhado em render() (ícone + 3 linhas): o rótulo "Categoria" não fica atrás da caixa.
        if (!isNote()) y += 36;
        if (isNote() && editable) {
            textBox = new MultiLineEditBox(font, x, y, w, 64, Component.translatable("closelook.field.note_text"),
                    Component.translatable("closelook.field.note_text"));
            textBox.setCharacterLimit(BoardRules.MAX_NOTE_TEXT);
            textBox.setValue(text);
            textBox.setValueListener(s -> text = s);
            addRenderableWidget(textBox);
        }
        if (isNote()) {
            y += 70;
            swatches = new ColorSwatches(x, y + 12, color, editable);
            y += 30;
        }
        if (!creating) {
            categoryBox = new EditBox(font, x, y + 12, w / 2 - 4, 16, Component.translatable("closelook.field.category"));
            categoryBox.setMaxLength(BoardRules.MAX_CATEGORY);
            categoryBox.setValue(category);
            categoryBox.setResponder(s -> category = s);
            categoryBox.setEditable(editable);
            addRenderableWidget(categoryBox);
            y += 32;
            if (canTransform()) {
                int sw = w / 2 - 2;
                addRenderableWidget(new AbstractSliderButton(x, y, sw, 20, Component.empty(), (rotation + 180) / 360.0) {
                    {
                        updateMessage();
                    }

                    @Override
                    protected void updateMessage() {
                        setMessage(Component.translatable("closelook.field.rotation", Math.round(rotation)));
                    }

                    @Override
                    protected void applyValue() {
                        rotation = Math.round((float) (value * 360 - 180) / 5f) * 5f;
                    }
                });
                addRenderableWidget(new AbstractSliderButton(x + sw + 4, y, sw, 20, Component.empty(),
                        (scale - BoardRules.MIN_SCALE) / (BoardRules.MAX_SCALE - BoardRules.MIN_SCALE)) {
                    {
                        updateMessage();
                    }

                    @Override
                    protected void updateMessage() {
                        setMessage(Component.translatable("closelook.field.scale", Math.round(scale * 100)));
                    }

                    @Override
                    protected void applyValue() {
                        scale = Mth.clamp(Math.round((float) (BoardRules.MIN_SCALE + value
                                * (BoardRules.MAX_SCALE - BoardRules.MIN_SCALE)) * 20f) / 20f, BoardRules.MIN_SCALE, BoardRules.MAX_SCALE);
                    }
                });
            }
        }

        int by = py + ph - 28;
        int bw = (pw - 28) / 2;
        boolean canSave = editable || canTransform();
        if (canSave) {
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(creating ? "closelook.button.create" : "closelook.button.save"),
                    b -> save()).bounds(px + 12, by, bw, 20).build());
        }
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable(canSave ? "gui.cancel" : "gui.done"),
                b -> onClose()).bounds(canSave ? px + 16 + bw : px + (pw - bw) / 2, by, bw, 20).build());
    }

    private void save() {
        UUID inv = board.investigationId();
        var ctx = board.view().context();
        int c = swatches == null ? color : swatches.color();
        if (creating) {
            board.send(C2SBoardOp.addNote(inv, ctx, createX, createY, title, text, c, linkTo));
        } else {
            InvestigationElement e = element();
            if (e == null) {
                onClose();
                return;
            }
            boolean contentChanged = !title.equals(e.title()) || !category.equals(e.category())
                    || (isNote() && (!text.equals(BoardRules.noteText(e)) || c != BoardRules.noteColor(e)));
            if (contentChanged && canEditContent())
                board.send(C2SBoardOp.edit(inv, ctx, e.id(), baseVersion, title, text, c, category));
            if (canTransform() && (rotation != e.rotation() || scale != e.scale()))
                board.send(C2SBoardOp.transform(inv, ctx, e.id(), e.width(), e.height(), rotation, scale));
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        int x = px + 12;
        int y = py + 40;
        g.drawString(font, Component.translatable("closelook.field.title"), x, y - 10, CloseLookUi.LABEL, false);
        y += 30;
        InvestigationElement e = element();
        if (!creating && e != null) {
            Component type = Component.translatable(e.type().translationKey());
            g.drawString(font, type, px + pw - 12 - font.width(type), py + 8, CloseLookUi.MUTED, false);
        }
        if (isNote()) {
            g.drawString(font, Component.translatable("closelook.field.note_text"), x, y - 10, CloseLookUi.LABEL, false);
            if (textBox == null) {
                g.fill(x, y, px + pw - 12, y + 64, 0xFFF3EBC8);
                g.drawWordWrap(font, Component.literal(text), x + 4, y + 4, pw - 32, CloseLookUi.INK);
            }
            y += 70;
            g.drawString(font, Component.translatable("closelook.field.color"), x, y, CloseLookUi.LABEL, false);
            if (swatches != null) swatches.render(g, mx, my);
            y += 30;
        } else if (e != null) {
            ItemStack stack = ItemStack.of(e.data().getCompound(BoardRules.ITEM));
            br.com.closelook.client.compat.ClientCompat.INSTANCE.renderIcon(g, stack, x, y - 4);
            var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
            g.drawString(font, Component.translatable("closelook.board.item_count", stack.getCount()), x + 22, y - 4,
                    CloseLookUi.PAPER, false);
            if (key != null) g.drawString(font, key.toString(), x + 22, y + 6, CloseLookUi.MUTED, false);
            g.drawString(font, Component.translatable("closelook.compat.support", Component.translatable(
                    br.com.closelook.client.compat.ClientCompat.INSTANCE.level(stack).translationKey())), x + 22, y + 16, CloseLookUi.MUTED, false);
            y += 36;
        }
        if (!creating) {
            g.drawString(font, Component.translatable("closelook.field.category"), x, y, CloseLookUi.LABEL, false);
            if (!canEditContent() && !canTransform())
                g.drawString(font, Component.translatable("closelook.label.read_only"), px + pw - 12
                        - font.width(Component.translatable("closelook.label.read_only")), y, CloseLookUi.MUTED, false);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (swatches != null && swatches.click(mx, my)) return true;
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(board);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
