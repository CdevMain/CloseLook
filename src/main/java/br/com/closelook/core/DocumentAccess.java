package br.com.closelook.core;

import br.com.closelook.board.BoardRules;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Resolve no servidor o acesso a um documento a partir do contexto enviado pelo cliente.
 * <ul>
 *     <li>Pelo item: o documento precisa estar no slot informado do inventário de quem pede. Quem
 *     tem o documento lê; edita o dono (ou a administração).</li>
 *     <li>Pelo quadro: precisa de VIEW na investigação e o elemento precisa apontar para o documento.
 *     Edita o dono, a administração ou quem tem MANAGE_DOCUMENTS.</li>
 * </ul>
 * Conhecer o UUID de um documento nunca basta para lê-lo.
 */
public final class DocumentAccess {
    private DocumentAccess() {
    }

    public static ItemStack stackAt(ServerPlayer player, int slot) {
        return slot >= 0 && slot < player.getInventory().getContainerSize() ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
    }

    /** Máquina de escrever ao alcance com aquela folha no rolo, ou null. */
    @javax.annotation.Nullable
    public static br.com.closelook.block.TypewriterBlockEntity typewriter(ServerPlayer player, DocContext ctx) {
        var pos = ctx.typewriterPos();
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64 || !player.level().isLoaded(pos)) return null;
        if (!(player.level().getBlockEntity(pos) instanceof br.com.closelook.block.TypewriterBlockEntity be)) return null;
        ItemStack s = be.sheet();
        return DocumentItem.isDocument(s) && ctx.elementId().equals(DocumentItem.documentId(s)) ? be : null;
    }

    public static DocAccess resolve(ServerPlayer player, DocContext ctx) {
        if (ctx == null) return DocAccess.NONE;
        DocumentStorage docs = DocumentStorage.get(player.server);
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        if (ctx.kind() == DocContext.Kind.ITEM) {
            ItemStack stack = stackAt(player, ctx.slot());
            if (!DocumentItem.isDocument(stack)) return DocAccess.NONE;
            Document d = docs.get(DocumentItem.documentId(stack));
            if (d == null) return DocAccess.NONE;
            return new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.LETTER) {
            // Dentro da carta: quem tem a carta lê; editar segue as regras do documento.
            ItemStack inner = br.com.closelook.item.LetterItem.content(stackAt(player, ctx.slot()));
            if (!DocumentItem.isDocument(inner)) return DocAccess.NONE;
            Document d = docs.get(DocumentItem.documentId(inner));
            return d == null ? DocAccess.NONE : new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.TYPEWRITER) {
            var be = typewriter(player, ctx);
            if (be == null) return DocAccess.NONE;
            Document d = docs.get(ctx.elementId());
            return d == null ? DocAccess.NONE : new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.ADMIN) {
            if (!actor.serverAdmin()) return DocAccess.NONE;
            Document d = docs.get(ctx.elementId());
            return d == null ? DocAccess.NONE : new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.WORLD) {
            // Papel exposto no mundo: quem está ao alcance pode ler; editar segue as regras do documento.
            if (WorldDocuments.near(player, ctx.investigationId(), ctx.elementId()) == null) return DocAccess.NONE;
            Document d = docs.get(ctx.elementId());
            return d == null ? DocAccess.NONE : new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.FOLDER) {
            var folder = br.com.closelook.archive.FolderStorage.get(player.server).get(ctx.investigationId());
            if (!FolderManager.canRead(folder, actor) || !folder.holds(ctx.elementId())) return DocAccess.NONE;
            Document d = docs.get(ctx.elementId());
            return d == null ? DocAccess.NONE : new DocAccess(d, true, DocumentManager.canEdit(d, actor, false));
        }
        Investigation inv = storage.get(ctx.investigationId());
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) return DocAccess.NONE;
        InvestigationElement e = inv.elements().get(ctx.elementId());
        UUID docId = e == null ? null : BoardRules.documentId(e);
        Document d = docs.get(docId);
        if (d == null) return DocAccess.NONE;
        boolean manage = PermissionManager.has(storage, inv, player, InvestigationPermission.MANAGE_DOCUMENTS);
        return new DocAccess(d, true, DocumentManager.canEdit(d, actor, manage));
    }
}
