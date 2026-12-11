package br.com.closelook.core;

import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderEntry;
import br.com.closelook.network.DocContext;
import br.com.closelook.archive.FolderResult;
import br.com.closelook.archive.FolderRole;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.block.ArchiveBlockEntity;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.compat.BookAdapter;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.compat.CameraAdapter;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.item.ArchiveFolderItem;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.FolderContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.ArchiveView;
import br.com.closelook.network.dto.FolderView;
import br.com.closelook.network.packets.S2CArchiveView;
import br.com.closelook.network.packets.S2CFolderGone;
import br.com.closelook.network.packets.S2CFolderView;
import br.com.closelook.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Lado servidor do Bloco de Arquivo e das pastas: validação de contexto, itens físicos e telas abertas. */
public final class ArchiveService {
    private static final Map<UUID, BlockPos> ARCHIVE_VIEWERS = new ConcurrentHashMap<>();
    private static final Map<UUID, FolderContext> FOLDER_VIEWERS = new ConcurrentHashMap<>();

    private ArchiveService() {
    }

    public static void untrack(UUID player) {
        ARCHIVE_VIEWERS.remove(player);
        FOLDER_VIEWERS.remove(player);
    }

    public static void untrackFolder(UUID player) {
        FOLDER_VIEWERS.remove(player);
    }

    public static void clear() {
        ARCHIVE_VIEWERS.clear();
        FOLDER_VIEWERS.clear();
    }

    private static SharingManager.Actor actor(ServerPlayer p) {
        return SharingManager.Actor.of(InvestigationStorage.get(p.server), p);
    }

    private static void status(ServerPlayer p, BoardStatus s) {
        p.displayClientMessage(Component.translatable(s.translationKey()), true);
    }

    /** Bloco de Arquivo carregado e ao alcance de quem pede. */
    public static ArchiveBlockEntity archiveAt(ServerPlayer player, BlockPos pos) {
        if (pos == null || !player.level().isLoaded(pos)) return null;
        if (player.distanceToSqr(pos.getCenter()) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) {
            // Pilhas altas: vale a distância até qualquer bloco da pilha.
            BlockPos near = new BlockPos(pos.getX(), Math.max(pos.getY(), Math.min(player.blockPosition().getY(),
                    pos.getY() + br.com.closelook.block.ArchiveBlock.height(player.level(), pos) - 1)), pos.getZ());
            if (player.distanceToSqr(near.getCenter()) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return null;
        }
        if (!(player.level().getBlockState(pos).getBlock() instanceof br.com.closelook.block.ArchiveBlock)) return null;
        BlockPos root = br.com.closelook.block.ArchiveBlock.root(player.level(), pos);
        return player.level().getBlockEntity(root) instanceof ArchiveBlockEntity be ? be : null;
    }

    /** Espaços do Arquivo (15 por bloco da pilha). */
    public static int capacity(ArchiveBlockEntity be) {
        return be.getLevel() == null ? br.com.closelook.block.ArchiveBlock.SLOTS_PER_BLOCK
                : br.com.closelook.block.ArchiveBlock.capacity(be.getLevel(), be.getBlockPos());
    }

    /**
     * Um bloco da pilha saiu. As pastas que não cabem mais na parte de baixo (ou todas, se saiu a raiz) vão
     * para a parte de cima, se houver espaço; o que sobrar cai como item. Nada do conteúdo se perde.
     */
    public static void splitStack(ServerLevel level, BlockPos pos, br.com.closelook.block.ArchiveBlock block, ArchiveBlockEntity removed) {
        java.util.List<UUID> moving = new ArrayList<>(removed.folders());
        for (UUID id : moving) removed.remove(id);
        if (level.getBlockState(pos.below()).is(block)) {
            BlockPos lower = br.com.closelook.block.ArchiveBlock.root(level, pos.below());
            if (level.getBlockEntity(lower) instanceof ArchiveBlockEntity lb) {
                int cap = br.com.closelook.block.ArchiveBlock.capacity(level, lower);
                java.util.List<UUID> all = new ArrayList<>(lb.folders());
                for (int i = cap; i < all.size(); i++) {
                    lb.remove(all.get(i));
                    moving.add(all.get(i));
                }
            }
        }
        if (level.getBlockState(pos.above()).is(block) && level.getBlockEntity(pos.above()) instanceof ArchiveBlockEntity ub) {
            int cap = br.com.closelook.block.ArchiveBlock.capacity(level, pos.above());
            while (!moving.isEmpty() && ub.folders().size() < cap) ub.add(moving.remove(0));
        }
        FolderStorage folders = FolderStorage.get(level.getServer());
        for (UUID id : moving) {
            ArchiveFolder f = folders.get(id);
            if (f == null) continue;
            ItemStack item = new ItemStack(ModItems.ARCHIVE_FOLDER.get());
            ArchiveFolderItem.bind(item, f);
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, item);
        }
    }

    /** Resolve a pasta do contexto (dentro do Arquivo informado ou no slot do inventário). */
    public static ArchiveFolder resolve(ServerPlayer player, FolderContext ctx) {
        if (ctx == null) return null;
        FolderStorage folders = FolderStorage.get(player.server);
        if (ctx.kind() == FolderContext.Kind.ITEM)
            return folders.get(ArchiveFolderItem.folderId(DocumentAccess.stackAt(player, ctx.slot())));
        ArchiveBlockEntity be = archiveAt(player, ctx.pos());
        return be != null && be.contains(ctx.folderId()) ? folders.get(ctx.folderId()) : null;
    }

    // ------------------------------------------------------------------ Arquivo

    public static void openArchive(ServerPlayer player, BlockPos pos) {
        ArchiveBlockEntity be = archiveAt(player, pos);
        if (be == null) return;
        ARCHIVE_VIEWERS.put(player.getUUID(), be.getBlockPos().immutable());
        NetworkHandler.sendTo(player, new S2CArchiveView(archiveView(player, be)));
    }

    public static ArchiveView archiveView(ServerPlayer player, ArchiveBlockEntity be) {
        FolderStorage folders = FolderStorage.get(player.server);
        SharingManager.Actor a = actor(player);
        List<ArchiveView.Line> lines = new ArrayList<>();
        for (UUID id : be.folders()) {
            ArchiveFolder f = folders.get(id);
            if (f == null) continue;
            boolean read = FolderManager.canRead(f, a);
            lines.add(new ArchiveView.Line(id, read ? f.name : "", read ? f.ownerName : "", read ? f.entries.size() : 0, read,
                    FolderManager.canEdit(f, a)));
        }
        return new ArchiveView(be.getBlockPos(), lines, capacity(be), blankSlot(player) >= 0);
    }

    private static void refreshArchive(ServerPlayer origin, BlockPos pos) {
        for (Map.Entry<UUID, BlockPos> e : new ArrayList<>(ARCHIVE_VIEWERS.entrySet())) {
            if (!e.getValue().equals(pos)) continue;
            ServerPlayer p = origin.server.getPlayerList().getPlayer(e.getKey());
            ArchiveBlockEntity be = p == null ? null : archiveAt(p, pos);
            if (be == null) {
                ARCHIVE_VIEWERS.remove(e.getKey());
                continue;
            }
            NetworkHandler.sendTo(p, new S2CArchiveView(archiveView(p, be)));
        }
    }

    /** Clique com a pasta na mão: guarda no Arquivo. */
    public static boolean insertFromHand(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (ArchiveFolderItem.folderId(stack) == null) return false;
        insert(player, pos, stack);
        return true;
    }

    public static void insertSlot(ServerPlayer player, BlockPos pos, int slot) {
        ItemStack stack = DocumentAccess.stackAt(player, slot);
        if (ArchiveFolderItem.folderId(stack) == null) {
            player.displayClientMessage(Component.translatable("closelook.archive.only_folders"), true);
            return;
        }
        insert(player, pos, stack);
    }

    private static void insert(ServerPlayer player, BlockPos pos, ItemStack stack) {
        ArchiveBlockEntity be = archiveAt(player, pos);
        UUID id = ArchiveFolderItem.folderId(stack);
        ArchiveFolder f = FolderStorage.get(player.server).get(id);
        if (be == null || f == null) {
            status(player, BoardStatus.NOT_FOUND);
            return;
        }
        if (be.folders().size() >= capacity(be)) {
            status(player, BoardStatus.LIMIT_REACHED);
            return;
        }
        stack.shrink(1);
        be.add(id);
        player.displayClientMessage(Component.translatable("closelook.archive.stored", f.name), true);
        refreshArchive(player, be.getBlockPos());
    }

    public static void createFolder(ServerPlayer player, BlockPos pos, String name) {
        ArchiveBlockEntity be = archiveAt(player, pos);
        if (be == null) return;
        if (be.folders().size() >= capacity(be)) {
            status(player, BoardStatus.LIMIT_REACHED);
            return;
        }
        int blank = blankSlot(player);
        if (blank < 0) {
            player.displayClientMessage(Component.translatable("closelook.archive.need_blank"), true);
            return;
        }
        FolderResult r = FolderManager.create(FolderStorage.get(player.server), DocumentManager.maxDocuments(), actor(player), name);
        if (!r.ok()) {
            status(player, r.status());
            return;
        }
        player.getInventory().getItem(blank).shrink(1);
        be.add(r.folder().id);
        refreshArchive(player, be.getBlockPos());
    }

    private static int blankSlot(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (ArchiveFolderItem.isBlank(player.getInventory().getItem(i))) return i;
        return -1;
    }

    /** Pasta em branco do inventário vira uma pasta nomeada. */
    public static void createFromItem(ServerPlayer player, int slot, String name) {
        ItemStack stack = DocumentAccess.stackAt(player, slot);
        if (!ArchiveFolderItem.isBlank(stack)) {
            status(player, BoardStatus.INVALID);
            return;
        }
        FolderResult r = FolderManager.create(FolderStorage.get(player.server), DocumentManager.maxDocuments(), actor(player), name);
        if (!r.ok()) {
            status(player, r.status());
            return;
        }
        ItemStack folder = stack.split(1);
        ArchiveFolderItem.bind(folder, r.folder());
        if (stack.isEmpty()) player.getInventory().setItem(slot, folder);
        else if (!player.getInventory().add(folder)) player.drop(folder, false);
    }

    public static void takeFolder(ServerPlayer player, BlockPos pos, UUID id) {
        ArchiveBlockEntity be = archiveAt(player, pos);
        ArchiveFolder f = FolderStorage.get(player.server).get(id);
        if (be == null || f == null || !be.contains(id)) {
            status(player, BoardStatus.NOT_FOUND);
            return;
        }
        if (!FolderManager.canEdit(f, actor(player))) {
            status(player, BoardStatus.NO_PERMISSION);
            return;
        }
        be.remove(id);
        ItemStack item = new ItemStack(ModItems.ARCHIVE_FOLDER.get());
        ArchiveFolderItem.bind(item, f);
        if (!player.getInventory().add(item)) player.drop(item, false);
        refreshArchive(player, be.getBlockPos());
        closeFolderViews(player, id, be.getBlockPos());
    }

    /** Quebrar o Arquivo devolve as pastas como itens; nada do conteúdo se perde. */
    public static void dropFolders(ServerLevel level, BlockPos pos, ArchiveBlockEntity be) {
        FolderStorage folders = FolderStorage.get(level.getServer());
        for (UUID id : new ArrayList<>(be.folders())) {
            ArchiveFolder f = folders.get(id);
            be.remove(id);
            if (f == null) continue;
            ItemStack item = new ItemStack(ModItems.ARCHIVE_FOLDER.get());
            ArchiveFolderItem.bind(item, f);
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, item);
        }
    }

    // ------------------------------------------------------------------ pastas

    public static void openFolder(ServerPlayer player, FolderContext ctx) {
        ArchiveFolder f = resolve(player, ctx);
        if (f == null || !FolderManager.canRead(f, actor(player))) {
            InvestigationAccess.deny(player);
            return;
        }
        if (ctx.kind() == FolderContext.Kind.ITEM) ArchiveFolderItem.bind(DocumentAccess.stackAt(player, ctx.slot()), f);
        FOLDER_VIEWERS.put(player.getUUID(), ctx);
        NetworkHandler.sendTo(player, new S2CFolderView(folderView(player, f, ctx)));
    }

    public static FolderView folderView(ServerPlayer player, ArchiveFolder f, FolderContext ctx) {
        SharingManager.Actor a = actor(player);
        DocumentStorage docs = DocumentStorage.get(player.server);
        CharacterStorage chars = CharacterStorage.get(player.server);
        List<FolderView.Entry> entries = new ArrayList<>();
        for (FolderEntry e : f.entries) {
            String title = e.title(), detail = e.detail();
            boolean exists;
            if (e.kind() == FolderEntry.Kind.DOCUMENT) {
                var entry = docs.entry(e.ref());
                exists = entry != null;
                if (exists) {
                    title = entry.title();
                    detail = entry.type().name();
                }
            } else {
                CharacterSheet c = chars.get(e.ref());
                exists = c != null;
                if (exists) {
                    title = c.name;
                    detail = c.kind.name();
                }
            }
            entries.add(new FolderView.Entry(e.id(), e.kind().name(), e.ref(), title, detail, exists));
        }
        List<FolderView.Member> members = new ArrayList<>();
        for (ArchiveFolder.Member m : f.members.values()) members.add(new FolderView.Member(m.id(), m.name(), m.role().name()));
        List<FolderView.Sibling> siblings = new ArrayList<>();
        if (ctx.kind() == FolderContext.Kind.BLOCK) {
            ArchiveBlockEntity be = archiveAt(player, ctx.pos());
            if (be != null) {
                FolderStorage folders = FolderStorage.get(player.server);
                for (UUID id : be.folders()) {
                    ArchiveFolder o = folders.get(id);
                    if (o != null && !o.id.equals(f.id) && FolderManager.canEdit(o, a)) siblings.add(new FolderView.Sibling(o.id, o.name));
                }
            }
        }
        return new FolderView(ctx, f.id, f.name, f.ownerName == null ? "" : f.ownerName, f.createdAt, f.modifiedAt, entries, members,
                FolderManager.canEdit(f, a), FolderManager.canManage(f, a), siblings);
    }

    /** Atualiza quem está com a pasta aberta, o Arquivo onde ela está e o cache dos itens de pasta. */
    public static void folderChanged(ServerPlayer origin, ArchiveFolder f) {
        for (Map.Entry<UUID, FolderContext> e : new ArrayList<>(FOLDER_VIEWERS.entrySet())) {
            ServerPlayer p = origin.server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                FOLDER_VIEWERS.remove(e.getKey());
                continue;
            }
            ArchiveFolder viewing = resolve(p, e.getValue());
            if (viewing == null) {
                FOLDER_VIEWERS.remove(e.getKey());
                continue;
            }
            if (!viewing.id.equals(f.id)) continue;
            if (!FolderManager.canRead(f, actor(p))) {
                FOLDER_VIEWERS.remove(e.getKey());
                NetworkHandler.sendTo(p, new S2CFolderGone(f.id));
                continue;
            }
            NetworkHandler.sendTo(p, new S2CFolderView(folderView(p, f, e.getValue())));
        }
        for (Map.Entry<UUID, BlockPos> e : new ArrayList<>(ARCHIVE_VIEWERS.entrySet())) {
            ServerPlayer p = origin.server.getPlayerList().getPlayer(e.getKey());
            ArchiveBlockEntity be = p == null ? null : archiveAt(p, e.getValue());
            if (be != null && be.contains(f.id)) NetworkHandler.sendTo(p, new S2CArchiveView(archiveView(p, be)));
        }
        for (ServerPlayer p : origin.server.getPlayerList().getPlayers()) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++)
                if (f.id.equals(ArchiveFolderItem.folderId(inv.getItem(i)))) ArchiveFolderItem.bind(inv.getItem(i), f);
        }
    }

    private static void closeFolderViews(ServerPlayer origin, UUID folder, BlockPos pos) {
        for (Map.Entry<UUID, FolderContext> e : new ArrayList<>(FOLDER_VIEWERS.entrySet())) {
            FolderContext c = e.getValue();
            if (c.kind() == FolderContext.Kind.BLOCK && folder.equals(c.folderId()) && pos.equals(c.pos())) {
                FOLDER_VIEWERS.remove(e.getKey());
                ServerPlayer p = origin.server.getPlayerList().getPlayer(e.getKey());
                if (p != null) NetworkHandler.sendTo(p, new S2CFolderGone(folder));
            }
        }
    }

    private static void reply(ServerPlayer player, FolderResult r) {
        if (r.ok()) folderChanged(player, r.folder());
        else status(player, r.status());
    }

    public static void rename(ServerPlayer player, FolderContext ctx, String name) {
        reply(player, FolderManager.rename(FolderStorage.get(player.server), resolve(player, ctx), actor(player), name));
    }

    /**
     * Guarda na pasta um documento, ficha, nota/página/fotografia do Close Look ou um livro/foto
     * compatível de outro mod. O item físico sai do inventário; a pasta guarda a referência ao registro.
     */
    public static void store(ServerPlayer player, FolderContext ctx, int slot) {
        store(player, ctx, slot, -1);
    }

    /**
     * Conteúdo de uma entrada para a leitura como livro. Exige leitura da pasta; o documento ou a ficha é
     * resolvido pelo mesmo contexto de pasta usado ao abrir a entrada.
     */
    public static void bookEntry(ServerPlayer player, FolderContext ctx, UUID entryId) {
        ArchiveFolder f = resolve(player, ctx);
        if (f == null || !FolderManager.canRead(f, actor(player))) return;
        FolderEntry e = f.entry(entryId);
        if (e == null) return;
        DocContext dctx = DocContext.folder(f.id, e.ref());
        br.com.closelook.network.dto.DocumentView doc = null;
        br.com.closelook.network.dto.CharacterView ch = null;
        if (e.kind() == FolderEntry.Kind.DOCUMENT) {
            var acc = DocumentAccess.resolve(player, dctx);
            if (acc.read()) doc = DocumentService.view(player, acc, dctx, 0, br.com.closelook.network.dto.DocumentView.Mode.PREVIEW);
        } else {
            var acc = CharacterAccess.resolve(player, dctx);
            if (acc.read()) ch = CharacterService.view(player.server, acc, dctx, br.com.closelook.network.dto.CharacterView.Mode.PREVIEW);
        }
        NetworkHandler.sendTo(player, new br.com.closelook.network.packets.S2CFolderBookPage(f.id, e.id(), doc, ch));
    }

    /** Guarda o item do slot; com {@code at} >= 0 a entrada nova vai para essa posição (montagem do livro). */
    public static void store(ServerPlayer player, FolderContext ctx, int slot, int at) {
        ArchiveFolder f = resolve(player, ctx);
        SharingManager.Actor a = actor(player);
        FolderStorage folders = FolderStorage.get(player.server);
        if (f == null) {
            status(player, BoardStatus.NOT_FOUND);
            return;
        }
        if (!FolderManager.canEdit(f, a)) {
            status(player, BoardStatus.NO_PERMISSION);
            return;
        }
        ItemStack stack = DocumentAccess.stackAt(player, slot);
        DocumentStorage docs = DocumentStorage.get(player.server);
        FolderResult r;
        if (DocumentItem.documentId(stack) != null) {
            r = FolderManager.addDocument(folders, f, a, docs.get(DocumentItem.documentId(stack)));
        } else if (CharacterSheetItem.sheetId(stack) != null) {
            r = FolderManager.addCharacter(folders, f, a, CharacterStorage.get(player.server).get(CharacterSheetItem.sheetId(stack)));
        } else if (CompatRegistry.isExternal(stack)) {
            if (f.entries.size() >= FolderManager.MAX_ENTRIES) {
                status(player, BoardStatus.LIMIT_REACHED);
                return;
            }
            DocResult d = importExternal(player, stack);
            if (!d.ok()) {
                status(player, d.status());
                return;
            }
            r = FolderManager.addDocument(folders, f, a, d.document());
        } else {
            player.displayClientMessage(Component.translatable("closelook.folder.not_storable"), true);
            return;
        }
        if (r.ok()) {
            stack.shrink(1);
            if (at >= 0 && r.entry() != null) r = FolderManager.placeAt(folders, f, a, r.entry().id(), at);
        }
        reply(player, r);
    }

    private static DocResult importExternal(ServerPlayer player, ItemStack stack) {
        DocumentStorage docs = DocumentStorage.get(player.server);
        var key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String itemId = key == null ? "" : key.toString();
        CompoundTag stored = stack.copyWithCount(1).save(new CompoundTag());
        BookAdapter book = CompatRegistry.book(stack);
        if (book != null)
            return ExternalImport.importBook(docs, DocumentManager.maxDocuments(), actor(player), CompatRegistry.readBook(book, stack),
                    book.id(), book.level(), itemId, stored, false);
        CameraAdapter photo = CompatRegistry.photo(stack);
        if (photo != null)
            return ExternalImport.importPhoto(docs, DocumentManager.maxDocuments(), actor(player), CompatRegistry.readPhoto(photo, stack, player),
                    stack.getHoverName().getString(), photo.id(), photo.level(), itemId, stored, false);
        return DocResult.fail(BoardStatus.INVALID);
    }

    /** Item físico que volta para quem retira a entrada (o mesmo registro; o original, se era de outro mod). */
    public static ItemStack itemFor(DocumentStorage docs, CharacterStorage chars, FolderEntry e) {
        if (e.kind() == FolderEntry.Kind.DOCUMENT) {
            Document d = docs.get(e.ref());
            if (d == null) return ItemStack.EMPTY;
            if (d.source() != null && d.source().storedItem() != null) {
                ItemStack original = ItemStack.of(d.source().storedItem());
                d.source().setStoredItem(null);
                docs.put(d);
                return original;
            }
            ItemStack item = new ItemStack(ModItems.DOCUMENT.get());
            DocumentItem.bind(item, d);
            return item;
        }
        CharacterSheet c = chars.get(e.ref());
        if (c == null) return ItemStack.EMPTY;
        ItemStack item = new ItemStack(ModItems.CHARACTER_SHEET.get());
        CharacterSheetItem.bind(item, c);
        return item;
    }

    /** Retira a entrada: devolve o item físico ligado ao mesmo registro. */
    public static void take(ServerPlayer player, FolderContext ctx, UUID entryId) {
        FolderResult r = FolderManager.take(FolderStorage.get(player.server), resolve(player, ctx), actor(player), entryId);
        if (!r.ok()) {
            status(player, r.status());
            return;
        }
        ItemStack item = itemFor(DocumentStorage.get(player.server), CharacterStorage.get(player.server), r.entry());
        if (!item.isEmpty() && !player.getInventory().add(item)) player.drop(item, false);
        reply(player, r);
    }

    public static void move(ServerPlayer player, FolderContext ctx, UUID entryId, int delta) {
        reply(player, FolderManager.move(FolderStorage.get(player.server), resolve(player, ctx), actor(player), entryId, delta));
    }

    /** Move a entrada para outra pasta do mesmo Arquivo. */
    public static void transfer(ServerPlayer player, FolderContext ctx, UUID entryId, UUID target) {
        ArchiveFolder from = resolve(player, ctx);
        ArchiveFolder to = ctx.kind() == FolderContext.Kind.BLOCK ? resolve(player, FolderContext.block(ctx.pos(), target)) : null;
        FolderResult r = FolderManager.transfer(FolderStorage.get(player.server), from, to, actor(player), entryId);
        if (r.ok()) folderChanged(player, to);
        reply(player, r);
    }

    public static void share(ServerPlayer player, FolderContext ctx, String name, FolderRole role) {
        ArchiveFolder f = resolve(player, ctx);
        UUID target = null;
        String found = name;
        ServerPlayer online = player.server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            target = online.getUUID();
            found = online.getGameProfile().getName();
        } else {
            for (var p : InvestigationStorage.get(player.server).players())
                if (p.lastKnownName().equalsIgnoreCase(name)) {
                    target = p.playerId();
                    found = p.lastKnownName();
                    break;
                }
        }
        if (target == null) {
            player.displayClientMessage(Component.translatable("closelook.folder.player_not_found", name), true);
            return;
        }
        reply(player, FolderManager.share(FolderStorage.get(player.server), f, actor(player), target, found, role));
    }

    public static void unshare(ServerPlayer player, FolderContext ctx, UUID member) {
        reply(player, FolderManager.unshare(FolderStorage.get(player.server), resolve(player, ctx), actor(player), member));
    }
}
