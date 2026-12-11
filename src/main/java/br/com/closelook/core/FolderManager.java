package br.com.closelook.core;

import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderEntry;
import br.com.closelook.archive.FolderResult;
import br.com.closelook.archive.FolderRole;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;

import java.util.UUID;

/**
 * Regras das pastas de arquivo. Consultar: dono, participantes e administração. Organizar (guardar,
 * retirar, renomear, reordenar): dono, participantes com EDIT e administração. Compartilhar: só o
 * dono e a administração. Estar perto do Arquivo não dá acesso a nada.
 */
public final class FolderManager {
    public static final int MAX_NAME = 48;
    public static final int MAX_ENTRIES = 64;
    public static final int MAX_MEMBERS = 16;
    /** Capacidade antiga do Arquivo (hoje são 15 por bloco da pilha; ver ArchiveBlock). Não é mais usada nas regras. */
    @Deprecated
    public static final int MAX_FOLDERS_PER_ARCHIVE = 27;

    private FolderManager() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    public static boolean canRead(ArchiveFolder f, Actor a) {
        return f != null && (a.serverAdmin() || f.isOwner(a.id()) || f.members.containsKey(a.id()));
    }

    public static boolean canEdit(ArchiveFolder f, Actor a) {
        if (f == null || a.editLocked()) return false;
        if (a.serverAdmin() || f.isOwner(a.id())) return true;
        ArchiveFolder.Member m = f.members.get(a.id());
        return m != null && m.role() == FolderRole.EDIT;
    }

    public static boolean canManage(ArchiveFolder f, Actor a) {
        return f != null && !a.editLocked() && (a.serverAdmin() || f.isOwner(a.id()));
    }

    private static FolderResult done(FolderStorage s, ArchiveFolder f, FolderEntry e) {
        f.touch(now());
        s.put(f);
        return FolderResult.ok(f, e);
    }

    public static FolderResult create(FolderStorage s, int max, Actor a, String name) {
        if (a.editLocked()) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= max) return FolderResult.fail(BoardStatus.LIMIT_REACHED);
        String clean = BoardRules.clean(name, MAX_NAME, false);
        if (clean.isBlank()) return FolderResult.fail(BoardStatus.INVALID);
        ArchiveFolder f = new ArchiveFolder(UUID.randomUUID(), clean, a.id(), a.name(), now());
        return done(s, f, null);
    }

    public static FolderResult rename(FolderStorage s, ArchiveFolder f, Actor a, String name) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canEdit(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        String clean = BoardRules.clean(name, MAX_NAME, false);
        if (clean.isBlank()) return FolderResult.fail(BoardStatus.INVALID);
        f.name = clean;
        return done(s, f, null);
    }

    private static FolderResult add(FolderStorage s, ArchiveFolder f, Actor a, FolderEntry.Kind kind, UUID ref, String title, String detail) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canEdit(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        if (ref == null) return FolderResult.fail(BoardStatus.INVALID);
        if (f.holds(ref)) return FolderResult.fail(BoardStatus.INVALID);
        if (f.entries.size() >= MAX_ENTRIES) return FolderResult.fail(BoardStatus.LIMIT_REACHED);
        FolderEntry e = new FolderEntry(UUID.randomUUID(), kind, ref, title, detail, a.id(), now());
        f.entries.add(e);
        return done(s, f, e);
    }

    /** Guarda a referência de um documento (o item físico é retirado do inventário pelo chamador). */
    public static FolderResult addDocument(FolderStorage s, ArchiveFolder f, Actor a, Document d) {
        if (d == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        return add(s, f, a, FolderEntry.Kind.DOCUMENT, d.id(), d.title(), d.type().name());
    }

    public static FolderResult addCharacter(FolderStorage s, ArchiveFolder f, Actor a, CharacterSheet c) {
        if (c == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        return add(s, f, a, FolderEntry.Kind.CHARACTER, c.id, c.name, c.kind.name());
    }

    /** Remove a entrada (o chamador devolve o item físico a quem retirou). */
    public static FolderResult take(FolderStorage s, ArchiveFolder f, Actor a, UUID entryId) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canEdit(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        FolderEntry e = f.entry(entryId);
        if (e == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        f.entries.remove(e);
        return done(s, f, e);
    }

    public static FolderResult move(FolderStorage s, ArchiveFolder f, Actor a, UUID entryId, int delta) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canEdit(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        FolderEntry e = f.entry(entryId);
        if (e == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        int i = f.entries.indexOf(e), j = i + Integer.signum(delta);
        if (delta == 0 || j < 0 || j >= f.entries.size()) return FolderResult.fail(BoardStatus.INVALID);
        f.entries.remove(i);
        f.entries.add(j, e);
        return done(s, f, e);
    }

    /** Coloca a entrada na posição {@code index} (montagem da pasta como livro). */
    public static FolderResult placeAt(FolderStorage s, ArchiveFolder f, Actor a, UUID entryId, int index) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canEdit(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        FolderEntry e = f.entry(entryId);
        if (e == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        int i = f.entries.indexOf(e), j = Math.max(0, Math.min(f.entries.size() - 1, index));
        if (i == j) return FolderResult.ok(f, e);
        f.entries.remove(i);
        f.entries.add(j, e);
        return done(s, f, e);
    }

    /** Passa uma entrada para outra pasta (as duas precisam ser organizáveis por quem pede). */
    public static FolderResult transfer(FolderStorage s, ArchiveFolder from, ArchiveFolder to, Actor a, UUID entryId) {
        if (from == null || to == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (from.id.equals(to.id)) return FolderResult.fail(BoardStatus.INVALID);
        if (!canEdit(from, a) || !canEdit(to, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        FolderEntry e = from.entry(entryId);
        if (e == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (to.holds(e.ref())) return FolderResult.fail(BoardStatus.INVALID);
        if (to.entries.size() >= MAX_ENTRIES) return FolderResult.fail(BoardStatus.LIMIT_REACHED);
        from.entries.remove(e);
        to.entries.add(e);
        to.touch(now());
        s.put(to);
        return done(s, from, e);
    }

    public static FolderResult share(FolderStorage s, ArchiveFolder f, Actor a, UUID player, String name, FolderRole role) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        if (!canManage(f, a)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        if (player == null || f.isOwner(player)) return FolderResult.fail(BoardStatus.INVALID);
        if (!f.members.containsKey(player) && f.members.size() >= MAX_MEMBERS) return FolderResult.fail(BoardStatus.LIMIT_REACHED);
        f.members.put(player, new ArchiveFolder.Member(player, name == null ? "" : name, role == null ? FolderRole.READ : role));
        return done(s, f, null);
    }

    public static FolderResult unshare(FolderStorage s, ArchiveFolder f, Actor a, UUID player) {
        if (f == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        // O próprio participante pode sair da pasta.
        if (!canManage(f, a) && !a.id().equals(player)) return FolderResult.fail(BoardStatus.NO_PERMISSION);
        if (f.members.remove(player) == null) return FolderResult.fail(BoardStatus.NOT_FOUND);
        return done(s, f, null);
    }
}
