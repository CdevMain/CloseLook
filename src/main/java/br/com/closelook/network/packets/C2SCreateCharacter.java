package br.com.closelook.network.packets;

import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharResult;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.CharacterManager;
import br.com.closelook.core.CharacterService;
import br.com.closelook.core.DocumentAccess;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.DocumentService;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.core.SharingManager;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.CharacterView;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Cria uma ficha a partir de uma ficha em branco do inventário ou direto no quadro (ATTACH_DOCUMENTS). */
public record C2SCreateCharacter(int slot, UUID investigationId, AccessContext access, float x, float y,
                                 CharacterKind kind, String name) {

    public static C2SCreateCharacter fromItem(int slot, CharacterKind kind, String name) {
        return new C2SCreateCharacter(slot, null, AccessContext.RECORDER, 0, 0, kind, name);
    }

    public static C2SCreateCharacter onBoard(UUID inv, AccessContext access, float x, float y, CharacterKind kind, String name) {
        return new C2SCreateCharacter(-1, inv, access, x, y, kind, name);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(slot + 1);
        buf.writeBoolean(investigationId != null);
        if (investigationId != null) buf.writeUUID(investigationId);
        access.write(buf);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeEnum(kind);
        buf.writeUtf(name, 128);
    }

    public static C2SCreateCharacter decode(FriendlyByteBuf buf) {
        int slot = buf.readVarInt() - 1;
        UUID inv = buf.readBoolean() ? buf.readUUID() : null;
        return new C2SCreateCharacter(slot, inv, AccessContext.read(buf), buf.readFloat(), buf.readFloat(),
                buf.readEnum(CharacterKind.class), buf.readUtf(128));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        CharacterStorage chars = CharacterStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        if (investigationId == null) {
            ItemStack stack = DocumentAccess.stackAt(player, slot);
            if (!CharacterSheetItem.isBlank(stack)) {
                CharacterService.status(player, BoardStatus.INVALID);
                return;
            }
            CharResult r = CharacterManager.create(chars, DocumentManager.maxDocuments(), actor, kind, name);
            if (!r.ok()) {
                CharacterService.status(player, r.status());
                return;
            }
            ItemStack sheet = stack.split(1);
            CharacterSheetItem.bind(sheet, r.sheet());
            if (stack.isEmpty()) player.getInventory().setItem(slot, sheet);
            else if (!player.getInventory().add(sheet)) {
                player.drop(sheet, false);
                return;
            }
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++)
                if (r.sheet().id.equals(CharacterSheetItem.sheetId(inventory.getItem(i)))) {
                    CharacterService.open(player, DocContext.item(i), CharacterView.Mode.OPEN);
                    break;
                }
            return;
        }
        Investigation inv = storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.ATTACH_DOCUMENTS)) {
            CharacterService.status(player, BoardStatus.NO_PERMISSION);
            return;
        }
        if (inv.elements().size() >= BoardManager.maxElements()) {
            CharacterService.status(player, BoardStatus.LIMIT_REACHED);
            return;
        }
        CharResult r = CharacterManager.create(chars, DocumentManager.maxDocuments(), actor, kind, name);
        if (!r.ok()) {
            CharacterService.status(player, r.status());
            return;
        }
        BoardResult b = BoardManager.addCharacter(storage, BoardManager.maxElements(), inv, actor, x, y, r.sheet());
        DocumentService.boardResult(player, inv.id(), b);
    }
}
