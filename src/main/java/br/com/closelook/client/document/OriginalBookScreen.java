package br.com.closelook.client.document;

import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SCloseDocument;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

import java.util.List;

/**
 * Leitor original do Minecraft para livros importados (reaproveita a interface do jogo com o
 * conteúdo guardado). Ao fechar, volta ao quadro preservando o estado; "Detalhes" abre a ficha do
 * documento (origem, revisões, retirar o item).
 */
public class OriginalBookScreen extends BookViewScreen implements BoardChild {
    private final DocumentView view;
    private final Screen parent;

    public OriginalBookScreen(DocumentView view, Screen parent) {
        super(access(view.source().rawPages()));
        this.view = view;
        this.parent = parent;
    }

    private static BookAccess access(List<String> raw) {
        return new BookAccess() {
            @Override
            public int getPageCount() {
                return raw.size();
            }

            @Override
            public FormattedText getPageRaw(int index) {
                String page = raw.get(index);
                try {
                    Component c = Component.Serializer.fromJson(page);
                    return c != null ? c : FormattedText.of(page);
                } catch (RuntimeException e) {
                    return FormattedText.of(page);
                }
            }
        };
    }

    public static boolean canOpen(DocumentView v) {
        return v.source() != null && "BOOK".equals(v.source().kind()) && !v.source().rawPages().isEmpty() && !v.isRevision();
    }

    @Override
    public BoardScreen board() {
        return SlotPickScreen.boardOf(parent);
    }

    @Override
    protected void createMenuControls() {
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("closelook.button.details"),
                b -> Minecraft.getInstance().setScreen(new DocumentScreen(view, parent))).bounds(width / 2 - 100, 196, 98, 20).build());
        addRenderableWidget(br.com.closelook.client.screen.CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 + 2, 196, 98, 20).build());
    }

    @Override
    public void onClose() {
        NetworkHandler.sendToServer(new C2SCloseDocument());
        Minecraft.getInstance().setScreen(parent instanceof BoardScreen || parent instanceof BoardChild ? parent : null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
