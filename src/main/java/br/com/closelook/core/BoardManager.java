package br.com.closelook.core;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Operações do quadro investigativo executadas no servidor: notas, itens/blocos, posição,
 * dimensão, rotação, escala, edição, relações e grupos. Cada operação valida a permissão
 * correspondente, aplica os limites de {@link BoardRules} e devolve só o que mudou.
 * <ul>
 *     <li>CREATE_NOTES: criar notas (inclusive vinculadas)</li>
 *     <li>ADD_ELEMENTS: adicionar itens e blocos</li>
 *     <li>MOVE_ELEMENTS: mover, redimensionar, girar, escalar e organizar em grupos</li>
 *     <li>EDIT_ELEMENTS: editar conteúdo/categoria e remover elementos</li>
 *     <li>CREATE_RELATIONS: criar, editar e remover linhas</li>
 *     <li>ATTACH_DOCUMENTS: anexar documentos</li>
 * </ul>
 */
public final class BoardManager {
    private BoardManager() {
    }

    public static int maxElements() {
        return CloseLookConfig.SERVER.maxElementsPerInvestigation.get();
    }

    private static boolean can(Investigation inv, Actor a, InvestigationPermission p) {
        return PermissionManager.has(inv, a.id(), a.serverAdmin(), a.editLocked(), p);
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static BoardResult changed(InvestigationStorage storage, Investigation inv, Actor a, String action, String detail,
                                       BoardDelta delta) {
        if (action == null) inv.markModified(now());
        else inv.touch(now(), a.id(), a.name(), action, detail);
        storage.setDirty();
        return BoardResult.ok(delta);
    }

    // ---------------------------------------------------------------- elementos

    public static BoardResult addNote(InvestigationStorage storage, int maxElements, Investigation inv, Actor a,
                                      float x, float y, String title, String text, int color, UUID linkedTo) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.CREATE_NOTES)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        if (inv.elements().size() >= maxElements) return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        if (linkedTo != null && !inv.elements().containsKey(linkedTo)) return BoardResult.fail(BoardStatus.NOT_FOUND);
        CompoundTag data = new CompoundTag();
        data.putString(BoardRules.NOTE_TEXT, BoardRules.clean(text, BoardRules.MAX_NOTE_TEXT, true));
        data.putInt(BoardRules.NOTE_COLOR, BoardRules.rgb(color));
        if (linkedTo != null) data.putUUID(BoardRules.LINKED, linkedTo);
        String cleanTitle = BoardRules.clean(title, BoardRules.MAX_TITLE, false);
        InvestigationElement e = new InvestigationElement(UUID.randomUUID(), ElementType.NOTE, cleanTitle,
                BoardRules.clampCoord(x), BoardRules.clampCoord(y), BoardRules.NOTE_W, BoardRules.NOTE_H, data, a.id(), now());
        inv.elements().put(e.id(), e);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, "note_added", cleanTitle, d);
    }

    /**
     * Adiciona ao quadro uma referência a um item/bloco do inventário. O item não é consumido:
     * o quadro guarda uma cópia (id, quantidade e NBT, este limitado em tamanho).
     */
    public static BoardResult addItem(InvestigationStorage storage, int maxElements, Investigation inv, Actor a,
                                      float x, float y, ItemStack stack) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.ADD_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        if (stack == null || stack.isEmpty()) return BoardResult.fail(BoardStatus.INVALID);
        if (inv.elements().size() >= maxElements) return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        ItemStack copy = stack.copy();
        String title = BoardRules.clean(copy.getHoverName().getString(), BoardRules.MAX_TITLE, false);
        CompoundTag data = new CompoundTag();
        CompoundTag itemTag = copy.save(new CompoundTag());
        if (BoardRules.tagBytes(itemTag) > BoardRules.MAX_ITEM_TAG_BYTES) {
            ItemStack bare = new ItemStack(copy.getItem(), copy.getCount());
            itemTag = bare.save(new CompoundTag());
            data.putBoolean(BoardRules.ITEM_TRIMMED, true);
        }
        data.put(BoardRules.ITEM, itemTag);
        ElementType type = copy.getItem() instanceof BlockItem ? ElementType.BLOCK : ElementType.ITEM;
        InvestigationElement e = new InvestigationElement(UUID.randomUUID(), type, title,
                BoardRules.clampCoord(x), BoardRules.clampCoord(y), BoardRules.ITEM_W, BoardRules.ITEM_H, data, a.id(), now());
        inv.elements().put(e.id(), e);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        var key = ForgeRegistries.ITEMS.getKey(copy.getItem());
        return changed(storage, inv, a, type == ElementType.BLOCK ? "block_added" : "item_added",
                key == null ? title : title + " (" + key + ")", d);
    }

    /**
     * Anexa um documento ao quadro como referência (o documento continua sendo o mesmo, com a mesma
     * identidade). Exige ATTACH_DOCUMENTS; cada documento aparece no máximo uma vez por quadro.
     */
    public static BoardResult addDocument(InvestigationStorage storage, int maxElements, Investigation inv, Actor a,
                                          float x, float y, Document doc) {
        if (inv == null || doc == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.ATTACH_DOCUMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        if (inv.elements().size() >= maxElements || attachments(inv) >= br.com.closelook.config.CloseLookConfig.maxAttachments())
            return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        for (InvestigationElement other : inv.elements().values())
            if (doc.id().equals(BoardRules.documentId(other))) return BoardResult.fail(BoardStatus.INVALID);
        ElementType type = doc.type().elementType();
        float[] size = BoardRules.documentSize(type, InvestigationElement.DisplayMode.COMPACT);
        CompoundTag data = new CompoundTag();
        data.putUUID(BoardRules.DOC, doc.id());
        writeDocumentCache(data, doc);
        InvestigationElement e = new InvestigationElement(UUID.randomUUID(), type, doc.title(),
                BoardRules.clampCoord(x), BoardRules.clampCoord(y), size[0], size[1], data, a.id(), now());
        inv.elements().put(e.id(), e);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, "document_attached", doc.title(), d);
    }

    /** Coloca uma ficha de personagem no quadro (por referência; uma vez por quadro). */
    public static BoardResult addCharacter(InvestigationStorage storage, int maxElements, Investigation inv, Actor a,
                                           float x, float y, br.com.closelook.character.CharacterSheet c) {
        if (inv == null || c == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.ATTACH_DOCUMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        if (inv.elements().size() >= maxElements || attachments(inv) >= br.com.closelook.config.CloseLookConfig.maxAttachments())
            return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        for (InvestigationElement other : inv.elements().values())
            if (c.id.equals(BoardRules.characterId(other))) return BoardResult.fail(BoardStatus.INVALID);
        float[] size = BoardRules.characterSize(InvestigationElement.DisplayMode.COMPACT);
        CompoundTag data = new CompoundTag();
        data.putUUID(BoardRules.CHAR, c.id);
        writeCharacterCache(data, c);
        InvestigationElement e = new InvestigationElement(UUID.randomUUID(), ElementType.CHARACTER, c.name,
                BoardRules.clampCoord(x), BoardRules.clampCoord(y), size[0], size[1], data, a.id(), now());
        inv.elements().put(e.id(), e);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, "character_attached", c.name, d);
    }

    /** Anexos do quadro: documentos, fotografias e fichas referenciados. */
    public static int attachments(Investigation inv) {
        int n = 0;
        for (InvestigationElement e : inv.elements().values())
            if (BoardRules.documentId(e) != null || BoardRules.characterId(e) != null) n++;
        return n;
    }

    private static void writeCharacterCache(CompoundTag data, br.com.closelook.character.CharacterSheet c) {
        data.putString(BoardRules.CHAR_KIND, c.kind.name());
        data.putString(BoardRules.CHAR_STATUS, c.status.name());
        data.putString(BoardRules.CHAR_PHOTO, c.photo);
        data.putInt(BoardRules.DOC_REV, c.revision);
    }

    /** Atualiza em todos os quadros o cache (nome, tipo, status, foto) das fichas alteradas. */
    public static Map<UUID, BoardDelta> syncCharacter(InvestigationStorage storage, br.com.closelook.character.CharacterSheet c) {
        Map<UUID, BoardDelta> out = new LinkedHashMap<>();
        for (Investigation inv : storage.all()) {
            for (InvestigationElement e : inv.elements().values()) {
                if (!c.id.equals(BoardRules.characterId(e))) continue;
                if (e.title().equals(c.name) && e.data().getInt(BoardRules.DOC_REV) == c.revision) continue;
                e.setTitle(c.name);
                writeCharacterCache(e.data(), c);
                out.computeIfAbsent(inv.id(), k -> new BoardDelta()).elements.add(e);
            }
        }
        if (!out.isEmpty()) {
            long now = now();
            for (UUID id : out.keySet()) storage.get(id).markModified(now);
            storage.setDirty();
        }
        return out;
    }

    private static void writeDocumentCache(CompoundTag data, Document doc) {
        data.putString(BoardRules.DOC_TYPE, doc.type().name());
        data.putInt(BoardRules.DOC_REV, doc.revision());
        data.putString(BoardRules.DOC_STATE, doc.state().name());
    }

    /** Alterna documento entre miniatura compacta e tamanho fixo maior (salvo na investigação). */
    public static BoardResult setDisplayMode(InvestigationStorage storage, Investigation inv, Actor a, UUID id,
                                             InvestigationElement.DisplayMode mode) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(id);
        if (e == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        boolean isChar = BoardRules.characterId(e) != null;
        if ((!isChar && BoardRules.documentId(e) == null) || e.type() == ElementType.BOOK || mode == null)
            return BoardResult.fail(BoardStatus.INVALID);
        float[] size = isChar ? BoardRules.characterSize(mode) : BoardRules.documentSize(e.type(), mode);
        e.setDisplayMode(mode);
        e.setSize(size[0], size[1]);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, null, null, d);
    }

    /**
     * Atualiza, em todos os quadros, o cache (título, revisão, estado) dos elementos que apontam
     * para o documento. Devolve o delta de cada investigação alterada.
     */
    public static Map<UUID, BoardDelta> syncDocument(InvestigationStorage storage, Document doc) {
        Map<UUID, BoardDelta> out = new LinkedHashMap<>();
        for (Investigation inv : storage.all()) {
            for (InvestigationElement e : inv.elements().values()) {
                if (!doc.id().equals(BoardRules.documentId(e))) continue;
                if (e.title().equals(doc.title()) && BoardRules.documentRevision(e) == doc.revision()
                        && doc.state().name().equals(e.data().getString(BoardRules.DOC_STATE))) continue;
                e.setTitle(doc.title());
                writeDocumentCache(e.data(), doc);
                out.computeIfAbsent(inv.id(), k -> new BoardDelta()).elements.add(e);
            }
        }
        if (!out.isEmpty()) {
            long now = now();
            for (UUID id : out.keySet()) storage.get(id).markModified(now);
            storage.setDirty();
        }
        return out;
    }

    public static BoardResult move(InvestigationStorage storage, Investigation inv, Actor a, UUID id, float x, float y) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(id);
        if (e == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        e.setPosition(BoardRules.clampCoord(x), BoardRules.clampCoord(y));
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, null, null, d);
    }

    /** Dimensão, rotação e escala (layout; não altera o conteúdo). */
    public static BoardResult transform(InvestigationStorage storage, Investigation inv, Actor a, UUID id,
                                        float w, float h, float rotation, float scale) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(id);
        if (e == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        e.setSize(BoardRules.clampSize(w), BoardRules.clampSize(h));
        e.setRotation(BoardRules.wrapRotation(rotation));
        e.setScale(BoardRules.clampScale(scale));
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, null, null, d);
    }

    /**
     * Edita título, categoria e, em notas, texto e cor. {@code expectedVersion} evita sobrescrever
     * silenciosamente a edição de outro jogador no mesmo elemento.
     */
    public static BoardResult edit(InvestigationStorage storage, Investigation inv, Actor a, UUID id, int expectedVersion,
                                   String title, String text, int color, String category) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.EDIT_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(id);
        if (e == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (e.version() != expectedVersion) return BoardResult.fail(BoardStatus.CONFLICT);
        String cleanTitle = BoardRules.clean(title, BoardRules.MAX_TITLE, false);
        // Itens e blocos mantêm o nome original quando o título vem vazio; documentos usam o título do documento.
        boolean document = BoardRules.documentId(e) != null || BoardRules.characterId(e) != null;
        if (!document && (e.type() == ElementType.NOTE || !cleanTitle.isEmpty())) e.setTitle(cleanTitle);
        e.setCategory(BoardRules.clean(category, BoardRules.MAX_CATEGORY, false));
        if (e.type() == ElementType.NOTE) {
            e.data().putString(BoardRules.NOTE_TEXT, BoardRules.clean(text, BoardRules.MAX_NOTE_TEXT, true));
            e.data().putInt(BoardRules.NOTE_COLOR, BoardRules.rgb(color));
        }
        e.bumpVersion();
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, "element_edited", e.title(), d);
    }

    /** Remove o elemento, as linhas ligadas a ele e o vínculo das notas que apontavam para ele. */
    public static BoardResult remove(InvestigationStorage storage, Investigation inv, Actor a, UUID id) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.EDIT_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(id);
        if (e == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        BoardDelta d = new BoardDelta();
        for (InvestigationRelation r : inv.relations().values()) if (r.touches(id)) d.removedRelations.add(r.id());
        inv.removeElement(id);
        d.removedElements.add(id);
        for (InvestigationElement other : inv.elements().values()) {
            if (id.equals(BoardRules.linked(other))) {
                other.data().remove(BoardRules.LINKED);
                d.elements.add(other);
            }
        }
        return changed(storage, inv, a, "element_removed", e.title(), d);
    }

    // ---------------------------------------------------------------- relações

    public static BoardResult addRelation(InvestigationStorage storage, int maxElements, Investigation inv, Actor a,
                                          UUID from, UUID to, int color, String type, String label, String description) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.CREATE_RELATIONS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        if (from == null || to == null || from.equals(to)) return BoardResult.fail(BoardStatus.INVALID);
        if (!inv.elements().containsKey(from) || !inv.elements().containsKey(to)) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (inv.relations().size() >= maxElements * BoardRules.RELATIONS_PER_ELEMENT)
            return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        InvestigationRelation r = new InvestigationRelation(UUID.randomUUID(), from, to, BoardRules.rgb(color),
                BoardRules.clean(type, BoardRules.MAX_RELATION_TYPE, false),
                BoardRules.clean(label, BoardRules.MAX_RELATION_LABEL, false),
                BoardRules.clean(description, BoardRules.MAX_RELATION_DESCRIPTION, true));
        inv.relations().put(r.id(), r);
        BoardDelta d = new BoardDelta();
        d.relations.add(r);
        return changed(storage, inv, a, "relation_added", inv.elements().get(from).title() + " → " + inv.elements().get(to).title(), d);
    }

    public static BoardResult editRelation(InvestigationStorage storage, Investigation inv, Actor a, UUID id,
                                           int color, String type, String label, String description) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.CREATE_RELATIONS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationRelation r = inv.relations().get(id);
        if (r == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        r.update(BoardRules.rgb(color), BoardRules.clean(type, BoardRules.MAX_RELATION_TYPE, false),
                BoardRules.clean(label, BoardRules.MAX_RELATION_LABEL, false),
                BoardRules.clean(description, BoardRules.MAX_RELATION_DESCRIPTION, true));
        BoardDelta d = new BoardDelta();
        d.relations.add(r);
        return changed(storage, inv, a, "relation_edited", r.label(), d);
    }

    public static BoardResult removeRelation(InvestigationStorage storage, Investigation inv, Actor a, UUID id) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.CREATE_RELATIONS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationRelation r = inv.relations().remove(id);
        if (r == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        BoardDelta d = new BoardDelta();
        d.removedRelations.add(id);
        return changed(storage, inv, a, "relation_removed", r.label(), d);
    }

    // ---------------------------------------------------------------- grupos

    /** Cria um grupo; se {@code firstElement} for informado, o elemento já entra nele. */
    public static BoardResult createGroup(InvestigationStorage storage, Investigation inv, Actor a, String name, int color,
                                          UUID firstElement) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        String clean = BoardRules.clean(name, BoardRules.MAX_GROUP_NAME, false);
        if (clean.isEmpty()) return BoardResult.fail(BoardStatus.INVALID);
        if (inv.groups().size() >= BoardRules.MAX_GROUPS) return BoardResult.fail(BoardStatus.LIMIT_REACHED);
        InvestigationElement first = firstElement == null ? null : inv.elements().get(firstElement);
        if (firstElement != null && first == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        InvestigationGroup g = new InvestigationGroup(UUID.randomUUID(), clean, BoardRules.rgb(color));
        inv.groups().put(g.id(), g);
        BoardDelta d = new BoardDelta();
        d.groups.add(g);
        if (first != null) {
            first.setGroupId(g.id());
            d.elements.add(first);
        }
        return changed(storage, inv, a, "group_created", clean, d);
    }

    public static BoardResult editGroup(InvestigationStorage storage, Investigation inv, Actor a, UUID id, String name, int color) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationGroup g = inv.groups().get(id);
        if (g == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        String clean = BoardRules.clean(name, BoardRules.MAX_GROUP_NAME, false);
        if (clean.isEmpty()) return BoardResult.fail(BoardStatus.INVALID);
        g.setName(clean);
        g.setColor(BoardRules.rgb(color));
        BoardDelta d = new BoardDelta();
        d.groups.add(g);
        return changed(storage, inv, a, "group_edited", clean, d);
    }

    /** Remove o grupo; os elementos continuam no quadro, apenas sem grupo. */
    public static BoardResult removeGroup(InvestigationStorage storage, Investigation inv, Actor a, UUID id) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationGroup g = inv.groups().remove(id);
        if (g == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        BoardDelta d = new BoardDelta();
        d.removedGroups.add(id);
        for (InvestigationElement e : inv.elements().values()) {
            if (id.equals(e.groupId())) {
                e.setGroupId(null);
                d.elements.add(e);
            }
        }
        return changed(storage, inv, a, "group_removed", g.name(), d);
    }

    /** Coloca o elemento em um grupo ou, com {@code groupId} nulo, retira de qualquer grupo. */
    public static BoardResult setGroup(InvestigationStorage storage, Investigation inv, Actor a, UUID elementId, UUID groupId) {
        if (inv == null) return BoardResult.fail(BoardStatus.NOT_FOUND);
        if (!can(inv, a, InvestigationPermission.MOVE_ELEMENTS)) return BoardResult.fail(BoardStatus.NO_PERMISSION);
        InvestigationElement e = inv.elements().get(elementId);
        if (e == null || (groupId != null && !inv.groups().containsKey(groupId))) return BoardResult.fail(BoardStatus.NOT_FOUND);
        e.setGroupId(groupId);
        BoardDelta d = new BoardDelta();
        d.elements.add(e);
        return changed(storage, inv, a, null, null, d);
    }
}
