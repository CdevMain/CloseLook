package br.com.closelook.core;

import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.compat.BookAdapter;
import br.com.closelook.compat.BookContent;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.compat.CameraAdapter;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.DocContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * Livros e fotografias de outros mods no Close Look:
 * <ul>
 *     <li>ATTACH: registra o conteúdo e anexa ao quadro; o item fica com o jogador;</li>
 *     <li>TRANSFER: como ATTACH, mas o item físico passa a ficar guardado na investigação;</li>
 *     <li>COPY: gasta um papel em branco do Close Look e gera um documento editável no inventário.</li>
 * </ul>
 */
public final class ExternalService {
    public enum Action {ATTACH, TRANSFER, COPY}

    private ExternalService() {
    }

    private static void status(ServerPlayer player, BoardStatus s) {
        player.displayClientMessage(Component.translatable(s.translationKey()), true);
    }

    private static DocResult importStack(ServerPlayer player, ItemStack stack, boolean editable, CompoundTag stored) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(player.server), player);
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String itemId = key == null ? "" : key.toString();
        BookAdapter book = CompatRegistry.book(stack);
        if (book != null) {
            BookContent c = CompatRegistry.readBook(book, stack);
            return ExternalImport.importBook(docs, DocumentManager.maxDocuments(), actor, c, book.id(), book.level(), itemId,
                    stored, editable);
        }
        CameraAdapter photo = CompatRegistry.photo(stack);
        if (photo != null) {
            byte[] png = CompatRegistry.readPhoto(photo, stack, player);
            return ExternalImport.importPhoto(docs, DocumentManager.maxDocuments(), actor, png, stack.getHoverName().getString(),
                    photo.id(), photo.level(), itemId, stored, editable);
        }
        return DocResult.fail(BoardStatus.INVALID);
    }

    /** Posição livre aproximada para itens anexados direto pelo bloco do quadro. */
    private static float[] freeSpot(Investigation inv) {
        int n = inv.elements().size();
        float maxX = 0;
        for (InvestigationElement e : inv.elements().values()) maxX = Math.max(maxX, e.x() + e.width());
        return n == 0 ? new float[]{0, 0} : new float[]{maxX + 16, (n % 4) * 24f};
    }

    /** Clique com o livro/fotografia na mão no quadro físico (anexar, sem consumir o item). */
    public static boolean attachFromHand(ServerPlayer player, UUID investigationId, net.minecraft.world.InteractionHand hand,
                                         AccessContext ctx) {
        if (!CompatRegistry.isExternal(player.getItemInHand(hand))) return false;
        Investigation inv = InvestigationStorage.get(player.server).get(investigationId);
        if (inv == null) return false;
        float[] p = freeSpot(inv);
        int slot = hand == net.minecraft.world.InteractionHand.OFF_HAND
                ? net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND : player.getInventory().selected;
        handle(player, investigationId, ctx, p[0], p[1], slot, Action.ATTACH);
        return true;
    }

    /**
     * Fita cassete clicada no quadro: entra como item (a própria fita, com etiqueta e gravação). No quadro ela não
     * toca; uma transcrição pode ser ligada a ela com uma relação. A fita continua com o jogador.
     */
    public static boolean pinCassette(ServerPlayer player, UUID investigationId, net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!br.com.closelook.audio.Cassette.is(held)) return false;
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(investigationId);
        if (inv == null) return false;
        float[] p = freeSpot(inv);
        BoardResult b = BoardManager.addItem(storage, BoardManager.maxElements(), inv, SharingManager.Actor.of(storage, player),
                p[0], p[1], held.copyWithCount(1));
        DocumentService.boardResult(player, inv.id(), b);
        if (b.status().ok()) player.displayClientMessage(Component.translatable("closelook.cassette.pinned"), true);
        else status(player, b.status());
        return true;
    }

    public static void handle(ServerPlayer player, UUID investigationId, AccessContext ctx, float x, float y, int slot, Action action) {
        ItemStack stack = DocumentAccess.stackAt(player, slot);
        if (stack.isEmpty() || !CompatRegistry.isExternal(stack)) {
            status(player, BoardStatus.INVALID);
            return;
        }
        if (action == Action.COPY) {
            copy(player, stack);
            return;
        }
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = investigationId == null ? null : storage.get(investigationId);
        if (inv == null || !PermissionManager.has(storage, inv, player, InvestigationPermission.ATTACH_DOCUMENTS)) {
            status(player, BoardStatus.NO_PERMISSION);
            return;
        }
        if (inv.elements().size() >= BoardManager.maxElements()) {
            status(player, BoardStatus.LIMIT_REACHED);
            return;
        }
        CompoundTag stored = action == Action.TRANSFER ? stack.copyWithCount(1).save(new CompoundTag()) : null;
        DocResult r = importStack(player, stack, false, stored);
        if (!r.ok()) {
            status(player, r.status());
            return;
        }
        if (action == Action.TRANSFER) stack.shrink(1);
        SharingManager.Actor actor = SharingManager.Actor.of(storage, player);
        BoardResult b = BoardManager.addDocument(storage, BoardManager.maxElements(), inv, actor, x, y, r.document());
        DocumentService.boardResult(player, inv.id(), b);
        if (b.status().ok())
            player.displayClientMessage(Component.translatable(action == Action.TRANSFER ? "closelook.compat.transferred"
                    : "closelook.compat.attached", r.document().title()), true);
    }

    private static void copy(ServerPlayer player, ItemStack source) {
        var inventory = player.getInventory();
        int blank = -1;
        for (int i = 0; i < inventory.getContainerSize(); i++)
            if (DocumentItem.isBlank(inventory.getItem(i))) {
                blank = i;
                break;
            }
        if (blank < 0) {
            player.displayClientMessage(Component.translatable("closelook.compat.need_blank"), true);
            return;
        }
        DocResult r = importStack(player, source, true, null);
        if (!r.ok()) {
            status(player, r.status());
            return;
        }
        ItemStack doc = inventory.getItem(blank).split(1);
        DocumentItem.bind(doc, r.document());
        if (!inventory.add(doc)) player.drop(doc, false);
        player.displayClientMessage(Component.translatable("closelook.compat.copied", r.document().title()), true);
    }

    /** Devolve o item transferido a quem pode gerenciar o documento. */
    public static void retrieve(ServerPlayer player, DocContext ctx) {
        DocAccess acc = DocumentAccess.resolve(player, ctx);
        if (!acc.read()) {
            InvestigationAccess.deny(player);
            return;
        }
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        boolean manage = canManageBoard(player, ctx);
        Document d = acc.document();
        CompoundTag item = ExternalImport.retrieveItem(DocumentStorage.get(player.server), d,
                SharingManager.Actor.of(storage, player), manage);
        if (item == null) {
            status(player, BoardStatus.NO_PERMISSION);
            return;
        }
        ItemStack stack = ItemStack.of(item);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        player.displayClientMessage(Component.translatable("closelook.compat.retrieved", d.title()), true);
        DocumentService.changed(player.server, d, player.getUUID());
    }

    /** MANAGE_DOCUMENTS na investigação do contexto de quadro. */
    public static boolean canManageBoard(ServerPlayer player, DocContext ctx) {
        if (ctx == null || ctx.kind() != DocContext.Kind.BOARD) return false;
        InvestigationStorage storage = InvestigationStorage.get(player.server);
        Investigation inv = storage.get(ctx.investigationId());
        return inv != null && PermissionManager.has(storage, inv, player, InvestigationPermission.MANAGE_DOCUMENTS);
    }
}
