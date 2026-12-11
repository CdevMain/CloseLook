package br.com.closelook.core;

import br.com.closelook.board.BoardRules;
import br.com.closelook.character.CharAccess;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Acesso a fichas, com as mesmas regras dos documentos: pelo item no inventário de quem pede ou por
 * um elemento do quadro (VIEW para ler, MANAGE_DOCUMENTS para editar fichas de outras pessoas).
 */
public final class CharacterAccess {
    private CharacterAccess() {
    }

    public static CharAccess resolve(ServerPlayer player, DocContext ctx) {
        if (ctx == null) return CharAccess.NONE;
        CharacterStorage chars = CharacterStorage.get(player.server);
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        if (ctx.kind() == DocContext.Kind.ITEM) {
            ItemStack stack = DocumentAccess.stackAt(player, ctx.slot());
            CharacterSheet c = chars.get(CharacterSheetItem.sheetId(stack));
            if (c == null) return CharAccess.NONE;
            return new CharAccess(c, true, CharacterManager.canEdit(c, actor, false));
        }
        if (ctx.kind() == DocContext.Kind.FOLDER) {
            var folder = br.com.closelook.archive.FolderStorage.get(player.server).get(ctx.investigationId());
            if (!FolderManager.canRead(folder, actor) || !folder.holds(ctx.elementId())) return CharAccess.NONE;
            CharacterSheet c = chars.get(ctx.elementId());
            return c == null ? CharAccess.NONE : new CharAccess(c, true, CharacterManager.canEdit(c, actor, false));
        }
        Investigation inv = storage.get(ctx.investigationId());
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.VIEW)) return CharAccess.NONE;
        InvestigationElement e = inv.elements().get(ctx.elementId());
        CharacterSheet c = e == null ? null : chars.get(BoardRules.characterId(e));
        if (c == null) return CharAccess.NONE;
        boolean manage = PermissionManager.has(storage, inv, player, InvestigationPermission.MANAGE_DOCUMENTS);
        return new CharAccess(c, true, CharacterManager.canEdit(c, actor, manage));
    }
}
