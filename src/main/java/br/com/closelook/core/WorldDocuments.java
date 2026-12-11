package br.com.closelook.core;

import br.com.closelook.board.BoardStatus;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.WallDocumentEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.world.PaperHolder;
import br.com.closelook.world.PaperSheet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Documentos físicos no mundo: papéis presos na parede e pilhas sobre superfícies. Ler é livre para
 * quem está ao alcance (o papel está exposto); editar segue as regras do documento; retirar é de
 * quem colocou o papel, do dono do documento e da administração.
 */
public final class WorldDocuments {
    public static final int MAX_PILE = 16;

    private WorldDocuments() {
    }

    private static SharingManager.Actor actor(ServerPlayer p) {
        return SharingManager.Actor.of(InvestigationStorage.get(p.server), p);
    }

    /** Primeira imagem da primeira página (a fotografia em si), para desenhar no mundo. */
    public static String coverImage(Document d) {
        if (d.type() != DocumentType.PHOTO || d.pages().isEmpty()) return "";
        DocumentPage p = d.pages().get(0);
        for (DocumentLayer l : p.layers) if (l.kind == DocumentLayer.Kind.IMAGE && l.image != null) return l.image;
        return "";
    }

    /** Notas do grupo da primeira página (0 se não for nota). */
    public static int noteCount(Document d) {
        return d.type().isNotes() && !d.pages().isEmpty() ? d.pages().get(0).notes : 0;
    }

    public static PaperSheet sheetFor(Document d, ItemStack stack, UUID placer, int seed) {
        ItemStack one = stack.copyWithCount(1);
        DocumentItem.bind(one, d);
        return new PaperSheet(d.id(), one, placer, d.owner(), d.type().name(), d.title(), coverImage(d), seed, noteCount(d));
    }

    public static final String LETTER = "LETTER", LETTER_OPEN = "LETTER_OPEN";

    /** Papel do mundo de uma carta: guarda a carta inteira; o documento é o papel de dentro (ou um id próprio, vazia). */
    public static PaperSheet letterSheet(ServerPlayer player, ItemStack stack, @Nullable Document inner, int seed) {
        ItemStack one = stack.copyWithCount(1);
        if (inner != null) br.com.closelook.item.LetterItem.bindContent(one, inner);
        boolean open = br.com.closelook.item.LetterItem.isOpen(one);
        UUID id = inner != null ? inner.id() : UUID.randomUUID();
        String title = open && inner != null ? inner.title() : "";
        return new PaperSheet(id, one, player.getUUID(), inner != null ? inner.owner() : player.getUUID(), open ? LETTER_OPEN : LETTER,
                title, "", seed, 0);
    }

    public static boolean isLetter(@Nullable PaperSheet s) {
        return s != null && s.stack().getItem() instanceof br.com.closelook.item.LetterItem;
    }

    /** O que vai para o mundo a partir do item na mão: documento ou carta. */
    @Nullable
    private static PaperSheet sheetOf(ServerPlayer player, ItemStack stack, int seed) {
        if (stack.getItem() instanceof br.com.closelook.item.LetterItem) {
            ItemStack inner = br.com.closelook.item.LetterItem.content(stack);
            Document d = DocumentItem.isDocument(inner) ? documentOf(player, inner) : null;
            if (DocumentItem.isDocument(inner) && d == null) return null;
            return letterSheet(player, stack, d, seed);
        }
        Document d = documentOf(player, stack);
        return d == null ? null : sheetFor(d, stack, player.getUUID(), seed);
    }

    public static boolean canTake(SharingManager.Actor a, PaperSheet s, @Nullable Document d) {
        if (a.editLocked()) return false;
        return a.serverAdmin() || a.id().equals(s.placer()) || (d != null && d.isOwner(a.id()));
    }

    /** Usado na montagem do {@link DocumentView}: o leitor pode retirar este papel do mundo? */
    public static boolean canTake(MinecraftServer server, DocContext ctx, SharingManager.Actor a, Document d) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity e = level.getEntity(ctx.investigationId());
            if (e instanceof PaperHolder h) {
                PaperSheet s = h.sheet(ctx.elementId());
                return s != null && canTake(a, s, d);
            }
        }
        return false;
    }

    /** Entidade de papel carregada, ao alcance do jogador e contendo o documento. */
    @Nullable
    public static PaperHolder near(ServerPlayer player, UUID entity, UUID document) {
        if (entity == null || document == null) return null;
        Entity e = ((ServerLevel) player.level()).getEntity(entity);
        if (!(e instanceof PaperHolder h) || e.isRemoved()) return null;
        if (player.distanceToSqr(e) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return null;
        return h.sheet(document) == null ? null : h;
    }

    /** Ao abrir, atualiza o cache exibido (título, tipo, fotografia) do papel. */
    public static void refresh(ServerPlayer player, DocContext ctx, Document d) {
        PaperHolder h = near(player, ctx.investigationId(), ctx.elementId());
        if (h == null) return;
        PaperSheet s = h.sheet(d.id());
        ItemStack stack = s.stack().copy();
        if (isLetter(s)) {
            br.com.closelook.item.LetterItem.bindContent(stack, d);
            boolean open = br.com.closelook.item.LetterItem.isOpen(stack);
            h.replace(s.withCache(d.owner(), open ? LETTER_OPEN : LETTER, open ? d.title() : "", "", stack, 0));
            return;
        }
        if (DocumentItem.isDocument(stack)) DocumentItem.bind(stack, d);
        h.replace(s.withCache(d.owner(), d.type().name(), d.title(), coverImage(d), stack, noteCount(d)));
    }

    public static void open(ServerPlayer player, Entity holder, UUID document) {
        if (holder instanceof PaperHolder h && isLetter(h.sheet(document))) {
            // Carta no mundo: vazia não tem o que ler; lacrada, abrir rompe o lacre e ela passa a aparecer aberta.
            PaperSheet s = h.sheet(document);
            ItemStack letter = s.stack().copy();
            if (!br.com.closelook.item.LetterItem.hasContent(letter)) {
                player.displayClientMessage(Component.translatable("closelook.letter.nothing"), true);
                return;
            }
            br.com.closelook.item.LetterItem.breakSeal(player, letter);
            h.replace(s.withCache(s.owner(), LETTER_OPEN, s.title(), "", letter, 0));
        }
        DocumentService.open(player, DocContext.world(holder.getUUID(), document), DocumentView.Mode.OPEN);
    }

    private static Document documentOf(ServerPlayer player, ItemStack stack) {
        UUID id = DocumentItem.documentId(stack);
        return id == null ? null : DocumentStorage.get(player.server).get(id);
    }

    /**
     * Colocação com o documento na mão (agachado): face lateral prende na parede; face de cima
     * começa ou aumenta uma pilha. Retorna se algo foi colocado.
     */
    public static boolean place(ServerPlayer player, ItemStack stack, BlockPos clicked, Direction face, Vec3 hit) {
        int seed = player.getRandom().nextInt();
        PaperSheet sheet = sheetOf(player, stack, seed);
        if (sheet == null) {
            player.displayClientMessage(Component.translatable(BoardStatus.NOT_FOUND.translationKey()), true);
            return false;
        }
        Level level = player.level();
        if (!level.mayInteract(player, clicked)) return false;
        if (face.getAxis().isHorizontal()) {
            WallDocumentEntity e = WallDocumentEntity.create(level, clicked.relative(face), face, sheet);
            if (e.survives() && e.collidesWithNeighbors(e.quadsWith(null))) {
                player.displayClientMessage(Component.translatable("closelook.world.no_room"), true);
                return false;
            }
            if (!e.survives()) {
                player.displayClientMessage(Component.translatable("closelook.world.cannot_place"), true);
                return false;
            }
            level.addFreshEntity(e);
            e.playPlacementSound();
            consume(player, stack);
            return true;
        }
        if (face != Direction.UP) {
            player.displayClientMessage(Component.translatable("closelook.world.cannot_place"), true);
            return false;
        }
        double top = DocumentPileEntity.supportTop(level, clicked);
        // Superfície parcial (laje, mesa): a pilha fica dentro do próprio bloco; cheia: no espaço de cima.
        boolean partial = !Double.isNaN(top) && top < clicked.getY() + 1;
        BlockPos space = partial ? clicked : clicked.above();
        DocumentPileEntity pile = pileAt(level, space);
        if (pile != null) return addToPile(player, pile, stack);
        if (Double.isNaN(top) || (!partial && !level.getBlockState(space).getCollisionShape(level, space).isEmpty())) {
            player.displayClientMessage(Component.translatable("closelook.world.cannot_place"), true);
            return false;
        }
        DocumentPileEntity created = new DocumentPileEntity(ModEntities.DOCUMENT_PILE.get(), level);
        double x = Math.max(clicked.getX() + 0.3, Math.min(clicked.getX() + 0.7, hit.x));
        double z = Math.max(clicked.getZ() + 0.3, Math.min(clicked.getZ() + 0.7, hit.z));
        created.moveTo(x, top, z, player.getYRot(), 0);
        created.add(sheet);
        level.addFreshEntity(created);
        level.playSound(null, x, top, z, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 1f);
        consume(player, stack);
        return true;
    }

    /** Prende mais um papel numa parede que já tem papel (fica ao lado, um pouco acima). */
    public static boolean addToWall(ServerPlayer player, WallDocumentEntity wall, ItemStack stack) {
        PaperSheet next = sheetOf(player, stack, player.getRandom().nextInt());
        if (next == null || wall.sheet(next.document()) != null) return false;
        if (player.distanceToSqr(wall) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return false;
        if (wall.isFull()) {
            player.displayClientMessage(Component.translatable("closelook.world.wall_full", br.com.closelook.world.WallLayout.MAX), true);
            return false;
        }
        // O novo papel (e o reposicionamento dos outros) não pode cobrir papéis ou molduras vizinhos.
        if (wall.collidesWithNeighbors(wall.quadsWith(next.display()))) {
            player.displayClientMessage(Component.translatable("closelook.world.no_room"), true);
            return false;
        }
        if (!wall.add(next)) return false;
        wall.playPlacementSound();
        consume(player, stack);
        return true;
    }

    /** Coloca uma fotografia numa moldura (na célula olhada, ou na primeira livre). */
    public static boolean addToFrame(ServerPlayer player, br.com.closelook.entity.PhotoFrameEntity frame, ItemStack stack, int slot) {
        Document d = documentOf(player, stack);
        if (d == null) return false;
        if (player.distanceToSqr(frame) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return false;
        if (!br.com.closelook.entity.PhotoFrameEntity.accepts(d)) {
            player.displayClientMessage(Component.translatable("closelook.frame.photos_only"), true);
            return false;
        }
        if (frame.sheet(d.id()) != null) return false;
        if (!frame.put(slot, sheetFor(d, stack, player.getUUID(), player.getRandom().nextInt()))) {
            player.displayClientMessage(Component.translatable("closelook.frame.full"), true);
            return false;
        }
        frame.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 1f, 1f);
        consume(player, stack);
        openFrameCrop(player, frame, d.id());
        return true;
    }

    /** Abre a tela de recorte de uma foto da moldura (escolher a área que aparece na janela). */
    public static void openFrameCrop(ServerPlayer player, br.com.closelook.entity.PhotoFrameEntity frame, UUID document) {
        int slot = frame.slotOf(document);
        PaperSheet s = frame.slot(slot);
        if (s == null || s.image().isEmpty() || !frame.canCrop(player)) return;
        if (player.distanceToSqr(frame) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return;
        br.com.closelook.network.NetworkHandler.sendTo(player, new br.com.closelook.network.packets.S2COpenFrameCrop(
                frame.getUUID(), document, s.image(), frame.crop(slot)));
    }

    /** Grava o recorte pedido pelo cliente (só quem pode mexer na moldura, de perto). */
    public static void setFrameCrop(ServerPlayer player, UUID frameId, UUID document, @Nullable float[] crop) {
        Entity e = ((ServerLevel) player.level()).getEntity(frameId);
        if (!(e instanceof br.com.closelook.entity.PhotoFrameEntity frame) || e.isRemoved()) return;
        if (player.distanceToSqr(frame) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR || !frame.canCrop(player)) return;
        frame.setCrop(frame.slotOf(document), crop);
    }

    /**
     * Fotografia de outro mod (Camerapture e afins) direto na moldura: a imagem é registrada como fotografia do
     * Close Look (para desenhar e abrir) e o item original fica guardado na moldura, voltando igual ao ser retirado.
     */
    public static boolean addModPhotoToFrame(ServerPlayer player, br.com.closelook.entity.PhotoFrameEntity frame, ItemStack stack, int slot) {
        var adapter = br.com.closelook.compat.CompatRegistry.photo(stack);
        if (adapter == null) return false;
        if (player.distanceToSqr(frame) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return false;
        if (frame.sheets().size() >= frame.capacity()) {
            player.displayClientMessage(Component.translatable("closelook.frame.full"), true);
            return false;
        }
        var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        byte[] png = br.com.closelook.compat.CompatRegistry.readPhoto(adapter, stack, player);
        var r = br.com.closelook.core.ExternalImport.importPhoto(DocumentStorage.get(player.server), DocumentManager.maxDocuments(),
                actor(player), png, stack.getHoverName().getString(), adapter.id(), adapter.level(), key == null ? "" : key.toString(),
                null, false);
        if (!r.ok()) {
            player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
            return false;
        }
        Document d = r.document();
        ItemStack original = stack.copyWithCount(1);
        PaperSheet sheet = new PaperSheet(d.id(), original, player.getUUID(), d.owner(), d.type().name(), d.title(), coverImage(d),
                player.getRandom().nextInt(), 0);
        if (!frame.put(slot, sheet)) return false;
        frame.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 1f, 1f);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        openFrameCrop(player, frame, d.id());
        return true;
    }

    /** Abre um papel específico de uma parede (o que está sob o contorno do cliente). */
    public static void openSheet(ServerPlayer player, UUID entity, UUID document) {
        PaperHolder h = near(player, entity, document);
        if (h instanceof Entity e) open(player, e, document);
    }

    /**
     * Gasta o papel da mão de verdade, também no criativo: o jogo devolve a quantidade da pilha que estava na mão
     * depois do clique, e um documento único acabaria em dois lugares (o mesmo laudo em toda pilha clicada).
     */
    private static void consume(ServerPlayer player, ItemStack stack) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i) == stack) {
                inv.setItem(i, stack.getCount() > 1 ? stack.copyWithCount(stack.getCount() - 1) : ItemStack.EMPTY);
                return;
            }
        }
        stack.shrink(1);
    }

    @Nullable
    public static DocumentPileEntity pileAt(Level level, BlockPos space) {
        List<DocumentPileEntity> l = level.getEntitiesOfClass(DocumentPileEntity.class, new AABB(space).inflate(0, 0.1, 0), e -> !e.isRemoved());
        return l.isEmpty() ? null : l.get(0);
    }

    public static boolean addToPile(ServerPlayer player, DocumentPileEntity pile, ItemStack stack) {
        if (!DocumentItem.isDocument(stack) && !(stack.getItem() instanceof br.com.closelook.item.LetterItem)) return false;
        PaperSheet next = sheetOf(player, stack, player.getRandom().nextInt());
        if (next == null) return false;
        if (player.distanceToSqr(pile) > InvestigationAccess.MAX_BLOCK_DISTANCE_SQR) return false;
        if (pile.isFull()) {
            player.displayClientMessage(Component.translatable("closelook.world.pile_full", MAX_PILE), true);
            return false;
        }
        if (pile.sheet(next.document()) != null) return false;
        pile.add(next);
        pile.playSound(SoundEvents.BOOK_PAGE_TURN, 1f, 1.1f);
        consume(player, stack);
        return true;
    }

    /** Retira o papel do mundo para o inventário de quem pode. */
    public static boolean take(ServerPlayer player, UUID entity, UUID document) {
        PaperHolder h = near(player, entity, document);
        if (h == null) {
            player.displayClientMessage(Component.translatable(BoardStatus.NOT_FOUND.translationKey()), true);
            return false;
        }
        PaperSheet s = h.sheet(document);
        Document d = DocumentStorage.get(player.server).get(document);
        if (!canTake(actor(player), s, d)) {
            player.displayClientMessage(Component.translatable("closelook.world.cannot_take"), true);
            return false;
        }
        h.remove(document);
        ItemStack stack = s.stack().copy();
        // Papel antigo guardado sem item válido: volta como documento de novo (não some).
        if (d != null && (stack.isEmpty() || (!DocumentItem.isDocument(stack) && !isLetter(s)
                && br.com.closelook.compat.CompatRegistry.photo(stack) == null))) stack = new ItemStack(br.com.closelook.registry.ModItems.DOCUMENT.get());
        if (d != null && DocumentItem.isDocument(stack)) DocumentItem.bind(stack, d);
        if (d != null && isLetter(s)) br.com.closelook.item.LetterItem.bindContent(stack, d);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.9f);
        // Quem estava lendo este papel pelo mundo perde o acesso (o papel saiu dali).
        if (d != null) DocumentService.changed(player.server, d, player.getUUID());
        return true;
    }
}
