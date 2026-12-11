package br.com.closelook.client.character;

import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterRules;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.C2SCreateCharacter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Nova ficha de personagem: tipo e nome (o resto é preenchido na própria ficha). */
public class CharacterCreateScreen extends Screen implements BoardChild {
    private final int slot;
    private final BoardScreen board;
    private final float bx, by;
    private CharacterKind kind = CharacterKind.SUSPECT;
    private String name = "";
    private Button create;
    private int px, py, pw, ph;

    private CharacterCreateScreen(int slot, BoardScreen board, float bx, float by) {
        super(Component.translatable("closelook.screen.create_character.title"));
        this.slot = slot;
        this.board = board;
        this.bx = bx;
        this.by = by;
    }

    public static CharacterCreateScreen forItem(int slot) {
        return new CharacterCreateScreen(slot, null, 0, 0);
    }

    public static CharacterCreateScreen forBoard(BoardScreen board, float x, float y) {
        return new CharacterCreateScreen(-1, board, x, y);
    }

    @Override
    public BoardScreen board() {
        return board;
    }

    @Override
    protected void init() {
        pw = Math.min(300, width - 20);
        ph = Math.min(220, height - 20);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        CharacterKind[] kinds = CharacterKind.values();
        int bw = (pw - 26) / 2;
        for (int i = 0; i < kinds.length; i++) {
            CharacterKind k = kinds[i];
            addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.literal((k == kind ? "▶ " : "") + Component.translatable(k.translationKey()).getString()),
                    b -> {
                        kind = k;
                        rebuildWidgets();
                    }).bounds(px + 10 + (i % 2) * (bw + 6), py + 30 + (i / 2) * 22, bw, 20).build());
        }
        int y = py + 30 + ((kinds.length + 1) / 2) * 22 + 14;
        EditBox box = new EditBox(font, px + 10, y, pw - 20, 16, Component.translatable("closelook.character.field.name"));
        box.setMaxLength(CharacterRules.MAX_NAME);
        box.setValue(name);
        box.setResponder(s -> {
            name = s;
            if (create != null) create.active = !s.isBlank();
        });
        addRenderableWidget(box);
        setInitialFocus(box);
        create = addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.create"), b -> create())
                .bounds(px + pw - 190, py + ph - 28, 88, 20).build());
        create.active = !name.isBlank();
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(px + pw - 98, py + ph - 28, 88, 20).build());
    }

    private void create() {
        if (name.isBlank()) return;
        if (board != null) {
            NetworkHandler.sendToServer(C2SCreateCharacter.onBoard(board.investigationId(), board.view().context(), bx, by, kind, name));
            Minecraft.getInstance().setScreen(board);
        } else {
            NetworkHandler.sendToServer(C2SCreateCharacter.fromItem(slot, kind, name));
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, CloseLookUi.BACKDROP);
        CloseLookUi.folder(g, px, py, pw, ph);
        g.drawString(font, getTitle(), px + 10, py + 8, CloseLookUi.PAPER, false);
        int y = py + 30 + ((CharacterKind.values().length + 1) / 2) * 22 + 4;
        g.drawString(font, Component.translatable("closelook.character.field.name"), px + 10, y, CloseLookUi.LABEL, false);
        super.render(g, mx, my, pt);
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
