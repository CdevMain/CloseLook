package br.com.closelook.core;

import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharAccess;
import br.com.closelook.character.CharResult;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterLink;
import br.com.closelook.character.CharacterRules;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageInfo;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Regras das fichas de personagens. Lê quem tem a ficha ou acesso ao quadro onde ela está; edita o
 * dono, a administração ou quem tem MANAGE_DOCUMENTS nesse quadro (bloqueio de edição vale sempre).
 */
public final class CharacterManager {
    private CharacterManager() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    public static boolean canEdit(CharacterSheet c, Actor a, boolean boardManage) {
        if (c == null || a.editLocked()) return false;
        return a.serverAdmin() || c.isOwner(a.id()) || boardManage;
    }

    private static CharResult guard(CharAccess acc) {
        if (acc == null || acc.sheet() == null) return CharResult.fail(BoardStatus.NOT_FOUND);
        if (!acc.edit()) return CharResult.fail(BoardStatus.NO_PERMISSION);
        return null;
    }

    private static CharResult done(CharacterStorage s, CharacterSheet c) {
        c.touch(now());
        s.put(c);
        return CharResult.ok(c);
    }

    public static CharResult create(CharacterStorage s, int max, Actor a, CharacterKind kind, String name) {
        if (a.editLocked()) return CharResult.fail(BoardStatus.NO_PERMISSION);
        if (!a.serverAdmin() && s.countOwnedBy(a.id()) >= max) return CharResult.fail(BoardStatus.LIMIT_REACHED);
        String clean = CharacterRules.line(name, CharacterRules.MAX_NAME);
        if (clean.isBlank()) return CharResult.fail(BoardStatus.INVALID);
        CharacterSheet c = new CharacterSheet(UUID.randomUUID(), clean, a.id(), a.name(), now());
        c.kind = kind == null ? CharacterKind.UNKNOWN : kind;
        return done(s, c);
    }

    /** Foto aceita: imagem existente enviada por quem edita (ou pela administração), ou a foto atual. */
    public static boolean photoAllowed(DocumentStorage docs, CharacterSheet c, Actor a, String hash) {
        if (hash == null || hash.isEmpty()) return true;
        if (hash.equals(c.photo)) return true;
        ImageInfo info = docs.image(hash);
        return info != null && (a.serverAdmin() || a.id().equals(info.uploader()));
    }

    public static CharResult update(CharacterStorage s, DocumentStorage docs, CharAccess acc, Actor a, int expectedRevision,
                                    CompoundTag raw) {
        CharResult g = guard(acc);
        if (g != null) return g;
        CharacterSheet c = acc.sheet();
        if (expectedRevision >= 0 && c.revision != expectedRevision) return CharResult.fail(BoardStatus.CONFLICT);
        String photo = raw.getString("photo");
        CharacterRules.apply(c, raw, photoAllowed(docs, c, a, photo));
        return done(s, c);
    }

    public static CharResult addRelation(CharacterStorage s, CharAccess acc, CharacterSheet target, String label) {
        CharResult g = guard(acc);
        if (g != null) return g;
        CharacterSheet c = acc.sheet();
        if (target == null) return CharResult.fail(BoardStatus.NOT_FOUND);
        if (target.id.equals(c.id)) return CharResult.fail(BoardStatus.INVALID);
        String clean = CharacterRules.line(label, CharacterRules.MAX_LABEL);
        c.relations.removeIf(l -> l.target().equals(target.id));
        if (c.relations.size() >= CharacterRules.MAX_RELATIONS) return CharResult.fail(BoardStatus.LIMIT_REACHED);
        c.relations.add(new CharacterLink(target.id, target.name, clean));
        return done(s, c);
    }

    public static CharResult removeRelation(CharacterStorage s, CharAccess acc, UUID target) {
        CharResult g = guard(acc);
        if (g != null) return g;
        if (!acc.sheet().relations.removeIf(l -> l.target().equals(target))) return CharResult.fail(BoardStatus.NOT_FOUND);
        return done(s, acc.sheet());
    }

    /** Vincula um documento ou fotografia que quem pede pode ler (validado pelo chamador). */
    public static CharResult linkDocument(CharacterStorage s, CharAccess acc, Document d) {
        CharResult g = guard(acc);
        if (g != null) return g;
        if (d == null) return CharResult.fail(BoardStatus.NOT_FOUND);
        CharacterSheet c = acc.sheet();
        for (CharacterLink l : c.documents) if (l.target().equals(d.id())) return CharResult.fail(BoardStatus.INVALID);
        if (c.documents.size() >= CharacterRules.MAX_DOCUMENTS) return CharResult.fail(BoardStatus.LIMIT_REACHED);
        c.documents.add(new CharacterLink(d.id(), d.title(), d.type().name()));
        return done(s, c);
    }

    public static CharResult unlinkDocument(CharacterStorage s, CharAccess acc, UUID doc) {
        CharResult g = guard(acc);
        if (g != null) return g;
        if (!acc.sheet().documents.removeIf(l -> l.target().equals(doc))) return CharResult.fail(BoardStatus.NOT_FOUND);
        return done(s, acc.sheet());
    }

    /** Usa como foto da ficha a imagem de uma fotografia já vinculada a ela. */
    public static CharResult photoFromDocument(CharacterStorage s, CharAccess acc, Document d) {
        CharResult g = guard(acc);
        if (g != null) return g;
        CharacterSheet c = acc.sheet();
        if (d == null || d.type() != DocumentType.PHOTO || c.documents.stream().noneMatch(l -> l.target().equals(d.id())))
            return CharResult.fail(BoardStatus.INVALID);
        for (DocumentPage p : d.pages())
            for (DocumentLayer l : p.layers)
                if (l.kind == DocumentLayer.Kind.IMAGE && l.image != null) {
                    c.photo = l.image;
                    return done(s, c);
                }
        return CharResult.fail(BoardStatus.INVALID);
    }

    /** Uma ficha pode mostrar a foto: é a sua própria foto (as imagens não viajam sem ficha legível). */
    public static boolean references(CharacterSheet c, String hash) {
        return c != null && hash != null && hash.equals(c.photo);
    }
}
