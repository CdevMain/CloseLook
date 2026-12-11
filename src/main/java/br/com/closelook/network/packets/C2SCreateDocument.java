package br.com.closelook.network.packets;

import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.DocumentAccess;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.DocumentService;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.core.SharingManager;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Cria um documento a partir de um papel em branco do inventário ({@code slot} &ge; 0) ou direto no
 * quadro de uma investigação ({@code investigationId}, exige ATTACH_DOCUMENTS).
 */
public record C2SCreateDocument(int slot, UUID investigationId, AccessContext access, float x, float y,
                                DocumentType type, String title, String image) {

    public static C2SCreateDocument fromItem(int slot, DocumentType type, String title, String image) {
        return new C2SCreateDocument(slot, null, AccessContext.RECORDER, 0, 0, type, title, image);
    }

    public static C2SCreateDocument onBoard(UUID inv, AccessContext access, float x, float y, DocumentType type,
                                            String title, String image) {
        return new C2SCreateDocument(-1, inv, access, x, y, type, title, image);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(slot + 1);
        buf.writeBoolean(investigationId != null);
        if (investigationId != null) buf.writeUUID(investigationId);
        access.write(buf);
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeEnum(type);
        buf.writeUtf(title, 128);
        buf.writeUtf(image == null ? "" : image, 64);
    }

    public static C2SCreateDocument decode(FriendlyByteBuf buf) {
        int slot = buf.readVarInt() - 1;
        UUID inv = buf.readBoolean() ? buf.readUUID() : null;
        return new C2SCreateDocument(slot, inv, AccessContext.read(buf), buf.readFloat(), buf.readFloat(),
                buf.readEnum(DocumentType.class), buf.readUtf(128), buf.readUtf(64));
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) process(player);
        ctx.get().setPacketHandled(true);
    }

    private void process(ServerPlayer player) {
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        String img = image.isEmpty() ? null : image;
        if (investigationId == null) {
            ItemStack stack = DocumentAccess.stackAt(player, slot);
            if (!DocumentItem.isBlank(stack)) {
                player.displayClientMessage(Component.translatable(BoardStatus.INVALID.translationKey()), true);
                return;
            }
            DocResult r = DocumentManager.create(docs, DocumentManager.maxDocuments(), actor, type, title, img);
            if (!r.ok()) {
                player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
                return;
            }
            // Só um exemplar do papel em branco vira o documento.
            ItemStack doc = stack.split(1);
            DocumentItem.bind(doc, r.document());
            if (stack.isEmpty()) player.getInventory().setItem(slot, doc);
            else if (!player.getInventory().add(doc)) {
                player.drop(doc, false);
                return;
            }
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                if (r.document().id().equals(DocumentItem.documentId(inventory.getItem(i)))) {
                    DocumentService.open(player, DocContext.item(i), DocumentView.Mode.OPEN);
                    break;
                }
            }
            return;
        }
        Investigation inv = storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.ATTACH_DOCUMENTS)) {
            player.displayClientMessage(Component.translatable(BoardStatus.NO_PERMISSION.translationKey()), true);
            return;
        }
        if (inv.elements().size() >= BoardManager.maxElements()) {
            player.displayClientMessage(Component.translatable(BoardStatus.LIMIT_REACHED.translationKey()), true);
            return;
        }
        DocResult r = DocumentManager.create(docs, DocumentManager.maxDocuments(), actor, type, title, img);
        if (!r.ok()) {
            player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
            return;
        }
        BoardResult b = BoardManager.addDocument(storage, BoardManager.maxElements(), inv, actor, x, y, r.document());
        DocumentService.boardResult(player, inv.id(), b);
    }
}
