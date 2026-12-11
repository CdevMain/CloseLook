package br.com.closelook.client;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.client.board.BoardChild;
import br.com.closelook.client.document.ClientDocuments;
import br.com.closelook.client.document.DocumentCreateScreen;
import br.com.closelook.client.document.DocumentEditorScreen;
import br.com.closelook.client.document.DocumentScreen;
import br.com.closelook.client.screen.BoardScreen;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.C2SOpenDocument;
import br.com.closelook.client.screen.InvestigationOverviewScreen;
import br.com.closelook.client.screen.InvestigationScreen;
import br.com.closelook.client.screen.InvestigationSelectScreen;
import br.com.closelook.client.screen.InviteScreen;
import br.com.closelook.client.screen.MembersScreen;
import br.com.closelook.client.screen.ReceivedInvitesScreen;
import br.com.closelook.client.screen.TransferOwnershipScreen;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.dto.BoardView;
import br.com.closelook.network.dto.InvestigationView;
import br.com.closelook.network.dto.MembersView;
import br.com.closelook.network.dto.ReceivedInvite;
import br.com.closelook.network.packets.S2CInvestigationList;
import br.com.closelook.network.packets.S2CPlayerSearch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/**
 * Executado somente no cliente físico (chamado via DistExecutor pelos pacotes S2C).
 * Pacotes com {@code refresh} vêm de alterações de outros jogadores: só atualizam telas já abertas.
 */
public final class ClientPacketHandler {
    private ClientPacketHandler() {
    }

    private static Screen current() {
        return Minecraft.getInstance().screen;
    }

    public static void openList(S2CInvestigationList msg) {
        Minecraft.getInstance().setScreen(new InvestigationSelectScreen(msg));
    }

    public static void openInvestigation(InvestigationView view, boolean refresh) {
        if (current() instanceof InvestigationOverviewScreen o && o.investigationId().equals(view.id())) {
            o.update(view, refresh);
            return;
        }
        if (refresh) return;
        Minecraft.getInstance().setScreen(new InvestigationOverviewScreen(view));
    }

    public static void openMembers(MembersView view, boolean refresh) {
        Screen screen = current();
        if (screen instanceof MembersScreen m && m.investigationId().equals(view.investigationId())) {
            m.update(view);
            return;
        }
        if (screen instanceof InviteScreen i && i.investigationId().equals(view.investigationId())) {
            i.parent().update(view);
            if (!refresh) Minecraft.getInstance().setScreen(i.parent());
            return;
        }
        if (screen instanceof TransferOwnershipScreen t && t.investigationId().equals(view.investigationId())) {
            t.parent().update(view);
            Minecraft.getInstance().setScreen(t.parent());
            return;
        }
        if (refresh) return;
        Minecraft.getInstance().setScreen(new MembersScreen(view));
    }

    public static void searchResults(S2CPlayerSearch msg) {
        if (current() instanceof InviteScreen i && i.investigationId().equals(msg.investigationId()))
            i.setResults(msg.query(), msg.results());
    }

    public static void openInvites(List<ReceivedInvite> invites) {
        Screen screen = current();
        if (screen instanceof ReceivedInvitesScreen r) {
            r.update(invites);
            return;
        }
        AccessContext back = screen instanceof InvestigationSelectScreen s ? s.context() : null;
        Minecraft.getInstance().setScreen(new ReceivedInvitesScreen(invites, back));
    }

    public static void inviteToast(String investigationName, String inviterName) {
        Minecraft mc = Minecraft.getInstance();
        SystemToast.add(mc.getToasts(), SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
                Component.translatable("closelook.toast.invite.title"),
                Component.translatable("closelook.toast.invite.body", inviterName, investigationName));
    }

    public static void openBoard(BoardView view, boolean refresh) {
        BoardScreen board = BoardScreen.active(view.investigationId());
        if (board != null) {
            board.applySnapshot(view);
            if (!refresh && current() != board && !(current() instanceof BoardChild)) Minecraft.getInstance().setScreen(board);
            return;
        }
        if (refresh) return;
        Minecraft.getInstance().setScreen(new BoardScreen(view));
    }

    public static void boardDelta(UUID investigationId, UUID actor, BoardDelta delta) {
        BoardScreen board = BoardScreen.active(investigationId);
        if (board != null) board.applyDelta(actor, delta);
    }

    public static void accessRevoked(UUID investigationId, String investigationName) {
        Minecraft mc = Minecraft.getInstance();
        BoardScreen board = BoardScreen.active(investigationId);
        if (board != null) {
            BoardScreen.forget();
            Screen screen = current();
            if (screen == board || screen instanceof BoardChild || screen instanceof ConfirmScreen) {
                mc.setScreen(null);
                mc.gui.setOverlayMessage(Component.translatable("closelook.message.access_lost", investigationName), false);
                return;
            }
        }
        if (current() instanceof InvestigationScreen s && s.investigationId().equals(investigationId)) {
            mc.setScreen(null);
            mc.gui.setOverlayMessage(Component.translatable("closelook.message.access_lost", investigationName), false);
        }
    }

    public static void useDocumentItem(int slot, boolean blank) {
        if (blank) Minecraft.getInstance().setScreen(DocumentCreateScreen.forItem(slot));
        else NetworkHandler.sendToServer(new C2SOpenDocument(DocContext.item(slot), false));
    }

    public static void document(DocumentView view) {
        ClientDocuments.put(view);
        if (view.mode() == DocumentView.Mode.PREVIEW) return;
        DocumentScreen active = DocumentScreen.active(view.id());
        Screen screen = current();
        if (screen instanceof DocumentEditorScreen e && e.documentId().equals(view.id())) {
            if (!view.isRevision()) e.parent().update(view);
            e.onServerView(view);
            return;
        }
        if (active != null) {
            active.update(view);
            if (view.mode() == DocumentView.Mode.OPEN && screen != active && !(screen instanceof BoardChild))
                Minecraft.getInstance().setScreen(active);
            return;
        }
        if (view.mode() != DocumentView.Mode.OPEN) return;
        Screen parent = null;
        if (view.context().kind() == DocContext.Kind.BOARD) parent = BoardScreen.active(view.context().investigationId());
        else if (view.context().kind() == DocContext.Kind.FOLDER) parent = folderParent(view.context().investigationId());
        else if (view.context().kind() == DocContext.Kind.WORLD) parent = br.com.closelook.client.world.PileScreen.active(view.context().investigationId());
        else if (view.context().kind() == DocContext.Kind.ADMIN) parent = br.com.closelook.client.admin.AdminScreen.active();
        // Livros importados abrem no leitor original do jogo sempre que o conteúdo original existe.
        if (br.com.closelook.client.document.OriginalBookScreen.canOpen(view)) {
            DocumentScreen.forget();
            Minecraft.getInstance().setScreen(new br.com.closelook.client.document.OriginalBookScreen(view, parent));
            return;
        }
        DocumentScreen opened = new DocumentScreen(view, parent);
        Minecraft.getInstance().setScreen(opened);
        // Máquina de escrever: vai direto para o editor da folha.
        if (view.context().kind() == DocContext.Kind.TYPEWRITER && view.canEdit() && !view.pages().isEmpty())
            Minecraft.getInstance().setScreen(new br.com.closelook.client.document.DocumentEditorScreen(opened, view, 0));
    }

    public static void documentGone(UUID id) {
        DocumentScreen active = DocumentScreen.active(id);
        if (active == null) return;
        Screen screen = current();
        if (screen == active || screen instanceof DocumentEditorScreen || screen instanceof BoardChild || screen instanceof ConfirmScreen)
            active.closeSilently();
        else DocumentScreen.forget();
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("closelook.document.access_lost"), false);
    }

    // ------------------------------------------------------------------ Fase 6: fichas

    public static void useCharacterItem(int slot, boolean blank) {
        if (blank) Minecraft.getInstance().setScreen(br.com.closelook.client.character.CharacterCreateScreen.forItem(slot));
        else NetworkHandler.sendToServer(br.com.closelook.network.packets.C2SCharacterOp.simple(DocContext.item(slot),
                br.com.closelook.network.packets.C2SCharacterOp.Op.OPEN));
    }

    public static void character(br.com.closelook.network.dto.CharacterView view) {
        if (view.mode() == br.com.closelook.network.dto.CharacterView.Mode.PREVIEW) return;
        var active = br.com.closelook.client.character.CharacterScreen.active(view.id());
        Screen screen = current();
        if (active != null) {
            active.update(view);
            if (view.mode() == br.com.closelook.network.dto.CharacterView.Mode.OPEN && screen != active && !(screen instanceof BoardChild))
                Minecraft.getInstance().setScreen(active);
            return;
        }
        if (view.mode() != br.com.closelook.network.dto.CharacterView.Mode.OPEN) return;
        Screen parent = null;
        if (view.context().kind() == DocContext.Kind.BOARD) parent = BoardScreen.active(view.context().investigationId());
        else if (view.context().kind() == DocContext.Kind.FOLDER) parent = folderParent(view.context().investigationId());
        Minecraft.getInstance().setScreen(new br.com.closelook.client.character.CharacterScreen(view, parent));
    }

    public static void characterGone(UUID id) {
        var active = br.com.closelook.client.character.CharacterScreen.active(id);
        if (active == null) return;
        active.closeSilently();
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("closelook.character.access_lost"), false);
    }

    // ------------------------------------------------------------------ Fase 7: Arquivo e pastas

    public static void useFolderItem(int slot, boolean blank) {
        var ctx = br.com.closelook.network.FolderContext.item(slot);
        if (blank) Minecraft.getInstance().setScreen(new br.com.closelook.client.archive.FolderNameScreen(null,
                Component.translatable("closelook.screen.folder_name.create"), "",
                name -> NetworkHandler.sendToServer(br.com.closelook.network.packets.C2SFolderOp.named(ctx,
                        br.com.closelook.network.packets.C2SFolderOp.Op.CREATE, name))));
        else NetworkHandler.sendToServer(br.com.closelook.network.packets.C2SFolderOp.of(ctx, br.com.closelook.network.packets.C2SFolderOp.Op.OPEN));
    }

    public static void archive(br.com.closelook.network.dto.ArchiveView view) {
        var active = br.com.closelook.client.archive.ArchiveScreen.active();
        if (active != null && active.view().pos().equals(view.pos())) {
            active.update(view);
            return;
        }
        Screen screen = current();
        // Atualização de um Arquivo enquanto outra tela do Close Look está aberta: só abre se nada estiver na frente.
        if (screen != null && !(screen instanceof br.com.closelook.client.archive.ArchiveScreen)) return;
        Minecraft.getInstance().setScreen(new br.com.closelook.client.archive.ArchiveScreen(view));
    }

    public static void folder(br.com.closelook.network.dto.FolderView view) {
        var active = br.com.closelook.client.archive.FolderScreen.active(view.id());
        if (active != null) {
            active.update(view);
            return;
        }
        Screen screen = current();
        Screen parent = view.context().kind() == br.com.closelook.network.FolderContext.Kind.BLOCK
                ? br.com.closelook.client.archive.ArchiveScreen.active() : null;
        if (screen != null && screen != parent) return;
        Minecraft.getInstance().setScreen(new br.com.closelook.client.archive.FolderScreen(view, parent));
    }

    /** Documento/ficha aberto da pasta volta para o livro, se for de lá que veio, ou para a lista. */
    private static Screen folderParent(UUID folder) {
        if (current() instanceof br.com.closelook.client.archive.FolderBookScreen b && b.folderId().equals(folder)) return b;
        return br.com.closelook.client.archive.FolderScreen.active(folder);
    }

    public static void folderGone(UUID id) {
        if (current() instanceof br.com.closelook.client.archive.FolderBookScreen b && b.folderId().equals(id)) {
            br.com.closelook.client.archive.FolderBookScreen.forget();
            var list = br.com.closelook.client.archive.FolderScreen.active(id);
            if (list != null) list.closeSilently();
            Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("closelook.folder.access_lost"), false);
            return;
        }
        var active = br.com.closelook.client.archive.FolderScreen.active(id);
        if (active == null) return;
        if (current() == active) active.closeSilently();
        else br.com.closelook.client.archive.FolderScreen.forget();
        Minecraft.getInstance().gui.setOverlayMessage(Component.translatable("closelook.folder.access_lost"), false);
    }
}
