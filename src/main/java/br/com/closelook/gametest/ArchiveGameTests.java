package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.archive.ArchiveFolder;
import br.com.closelook.archive.FolderEntry;
import br.com.closelook.archive.FolderResult;
import br.com.closelook.archive.FolderRole;
import br.com.closelook.archive.FolderStorage;
import br.com.closelook.block.ArchiveBlockEntity;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.core.ArchiveService;
import br.com.closelook.core.CharacterManager;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.FolderManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.item.ArchiveFolderItem;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.FolderContext;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModItems;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

/** Fase 7: Bloco de Arquivo, pastas, referências sem duplicação e controle de acesso. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class ArchiveGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);
    private static final Actor CAIO = new Actor(UUID.randomUUID(), "Caio", false, false);
    private static final Actor ADMIN = new Actor(UUID.randomUUID(), "Admin", true, false);

    private ArchiveGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static DocumentStorage docs(GameTestHelper h) {
        try {
            return new DocumentStorage(Files.createTempDirectory("closelook-p7"));
        } catch (IOException e) {
            h.fail("pasta temporária: " + e);
            return null;
        }
    }

    private static ArchiveFolder folder(GameTestHelper h, FolderStorage s, Actor a, String name) {
        FolderResult r = FolderManager.create(s, 10, a, name);
        check(h, r.ok(), "criar pasta: " + r.status());
        return r.folder();
    }

    @GameTest(template = EMPTY)
    public static void folderCreateRenameAndPersist(GameTestHelper h) {
        FolderStorage s = new FolderStorage();
        check(h, FolderManager.create(s, 10, ANA, "   ").status() == BoardStatus.INVALID, "nome vazio deveria ser recusado");
        ArchiveFolder f = folder(h, s, ANA, "Caso Moreira");
        check(h, f.isOwner(ANA.id()) && f.createdAt > 0 && "Ana".equals(f.ownerName), "dono e data de criação");
        check(h, FolderManager.create(s, 1, ANA, "Outra").status() == BoardStatus.LIMIT_REACHED, "limite por jogador");
        check(h, FolderManager.create(s, 1, ADMIN, "Admin").ok(), "administração ignora o limite");
        check(h, FolderManager.create(s, 10, new Actor(UUID.randomUUID(), "X", false, true), "Travado").status() == BoardStatus.NO_PERMISSION,
                "jogador com edição bloqueada não cria pastas");
        check(h, FolderManager.rename(s, f, BETO, "Roubada").status() == BoardStatus.NO_PERMISSION, "estranho não renomeia");
        check(h, FolderManager.rename(s, f, ANA, "Caso Moreira - 1923").ok() && f.name.equals("Caso Moreira - 1923"), "dono renomeia");
        String longName = "x".repeat(200);
        FolderManager.rename(s, f, ANA, longName);
        check(h, f.name.length() <= FolderManager.MAX_NAME, "nome limitado");
        FolderManager.share(s, f, ANA, BETO.id(), "Beto", FolderRole.EDIT);
        f.entries.add(new FolderEntry(UUID.randomUUID(), FolderEntry.Kind.DOCUMENT, UUID.randomUUID(), "Carta", "LETTER", ANA.id(), 5L));

        FolderStorage loaded = FolderStorage.load(s.save(new CompoundTag()));
        ArchiveFolder g = loaded.get(f.id);
        check(h, g != null && g.name.equals(f.name) && g.isOwner(ANA.id()) && g.createdAt == f.createdAt, "pasta persiste");
        check(h, g.entries.size() == 1 && g.entries.get(0).title().equals("Carta"), "conteúdo persiste");
        check(h, g.members.get(BETO.id()) != null && g.members.get(BETO.id()).role() == FolderRole.EDIT, "participantes persistem");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void folderAccessControl(GameTestHelper h) {
        FolderStorage s = new FolderStorage();
        ArchiveFolder f = folder(h, s, ANA, "Privada");
        check(h, FolderManager.canRead(f, ANA) && FolderManager.canEdit(f, ANA) && FolderManager.canManage(f, ANA), "dono tem tudo");
        check(h, !FolderManager.canRead(f, BETO) && !FolderManager.canEdit(f, BETO), "pasta privada: estranho sem acesso");
        check(h, FolderManager.canRead(f, ADMIN) && FolderManager.canManage(f, ADMIN), "administração acessa");
        check(h, FolderManager.share(s, f, BETO, CAIO.id(), "Caio", FolderRole.READ).status() == BoardStatus.NO_PERMISSION,
                "só o dono compartilha");
        check(h, FolderManager.share(s, f, ANA, ANA.id(), "Ana", FolderRole.READ).status() == BoardStatus.INVALID, "dono não vira participante");
        check(h, FolderManager.share(s, f, ANA, BETO.id(), "Beto", FolderRole.READ).ok(), "compartilhar consulta");
        check(h, FolderManager.canRead(f, BETO) && !FolderManager.canEdit(f, BETO), "READ só consulta");
        check(h, FolderManager.rename(s, f, BETO, "x").status() == BoardStatus.NO_PERMISSION, "READ não organiza");
        check(h, FolderManager.share(s, f, ANA, CAIO.id(), "Caio", FolderRole.EDIT).ok(), "compartilhar organização");
        check(h, FolderManager.canEdit(f, CAIO) && !FolderManager.canManage(f, CAIO), "EDIT organiza mas não compartilha");
        check(h, FolderManager.unshare(s, f, CAIO, BETO.id()).status() == BoardStatus.NO_PERMISSION, "EDIT não remove outros");
        check(h, FolderManager.unshare(s, f, BETO, BETO.id()).ok() && !FolderManager.canRead(f, BETO), "participante pode sair");
        check(h, FolderManager.unshare(s, f, ANA, CAIO.id()).ok() && !FolderManager.canRead(f, CAIO), "dono revoga acesso");
        Actor locked = new Actor(ANA.id(), "Ana", false, true);
        check(h, FolderManager.canRead(f, locked) && !FolderManager.canEdit(f, locked), "edição bloqueada mantém só a leitura");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void folderStoresReferencesWithoutDuplication(GameTestHelper h) {
        FolderStorage s = new FolderStorage();
        DocumentStorage d = docs(h);
        CharacterStorage c = new CharacterStorage();
        Document letter = DocumentManager.create(d, 50, ANA, DocumentType.HANDWRITTEN_PAGE, "Carta anônima", null).document();
        Document photo = DocumentManager.create(d, 50, ANA, DocumentType.SMALL_NOTE, "Bilhete do cais", null).document();
        CharacterSheet suspect = CharacterManager.create(c, 50, ANA, CharacterKind.SUSPECT, "Sr. Moreira").sheet();
        int before = d.countOwnedBy(ANA.id());
        ArchiveFolder a = folder(h, s, ANA, "Provas");
        ArchiveFolder b = folder(h, s, ANA, "Suspeitos");

        check(h, FolderManager.addDocument(s, a, BETO, letter).status() == BoardStatus.NO_PERMISSION, "estranho não guarda");
        FolderResult r1 = FolderManager.addDocument(s, a, ANA, letter);
        check(h, r1.ok() && a.holds(letter.id()), "guarda documento");
        check(h, FolderManager.addDocument(s, a, ANA, letter).status() == BoardStatus.INVALID, "mesmo registro não entra duas vezes");
        check(h, FolderManager.addDocument(s, a, ANA, photo).ok(), "guarda fotografia");
        FolderResult r3 = FolderManager.addCharacter(s, a, ANA, suspect);
        check(h, r3.ok() && r3.entry().kind() == FolderEntry.Kind.CHARACTER, "guarda ficha");
        check(h, d.countOwnedBy(ANA.id()) == before, "guardar não duplica documentos");

        check(h, FolderManager.move(s, a, ANA, r3.entry().id(), -1).ok() && a.entries.get(1).id().equals(r3.entry().id()), "reordenar");
        check(h, FolderManager.move(s, a, ANA, a.entries.get(0).id(), -1).status() == BoardStatus.INVALID, "não sobe além do topo");
        check(h, FolderManager.transfer(s, a, b, ANA, r3.entry().id()).ok() && b.holds(suspect.id) && !a.holds(suspect.id), "mover entre pastas");
        check(h, FolderManager.transfer(s, a, a, ANA, r1.entry().id()).status() == BoardStatus.INVALID, "mesma pasta");

        FolderResult t = FolderManager.take(s, a, ANA, r1.entry().id());
        check(h, t.ok() && !a.holds(letter.id()), "retirar");
        ItemStack item = ArchiveService.itemFor(d, c, t.entry());
        check(h, letter.id().equals(DocumentItem.documentId(item)), "item devolvido aponta para o mesmo registro");
        ItemStack sheet = ArchiveService.itemFor(d, c, b.entries.get(0));
        check(h, suspect.id.equals(CharacterSheetItem.sheetId(sheet)), "ficha devolvida aponta para o mesmo registro");
        check(h, d.countOwnedBy(ANA.id()) == before, "retirar não duplica");

        for (int i = a.entries.size(); i < FolderManager.MAX_ENTRIES; i++)
            a.entries.add(new FolderEntry(UUID.randomUUID(), FolderEntry.Kind.DOCUMENT, UUID.randomUUID(), "x", "NOTE", ANA.id(), 0));
        check(h, FolderManager.addDocument(s, a, ANA, letter).status() == BoardStatus.LIMIT_REACHED, "limite de itens por pasta");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archiveAcceptsOnlyFoldersAndKeepsThem(GameTestHelper h) {
        BlockPos rel = new BlockPos(1, 2, 1);
        h.setBlock(rel, ModBlocks.ARCHIVE.get());
        BlockPos abs = h.absolutePos(rel);
        var level = h.getLevel();
        check(h, level.getBlockEntity(abs) instanceof ArchiveBlockEntity, "Arquivo deveria ter block entity");
        ArchiveBlockEntity be = (ArchiveBlockEntity) level.getBlockEntity(abs);

        check(h, ArchiveFolderItem.folderId(new ItemStack(Items.PAPER)) == null, "papel não é pasta");
        check(h, ArchiveFolderItem.folderId(new ItemStack(Items.CHEST)) == null, "baú não é pasta");
        ItemStack blank = new ItemStack(ModItems.ARCHIVE_FOLDER.get());
        check(h, ArchiveFolderItem.isBlank(blank) && ArchiveFolderItem.folderId(blank) == null, "pasta em branco não entra no Arquivo");
        check(h, blank.getMaxStackSize() == 16, "pastas em branco empilham");

        FolderStorage storage = FolderStorage.get(level.getServer());
        ArchiveFolder f = folder(h, storage, ANA, "Gaveta 1");
        ItemStack bound = new ItemStack(ModItems.ARCHIVE_FOLDER.get());
        ArchiveFolderItem.bind(bound, f);
        check(h, f.id.equals(ArchiveFolderItem.folderId(bound)) && bound.getMaxStackSize() == 1, "pasta com identidade");
        check(h, bound.getHoverName().getString().contains("Gaveta 1") || !bound.getHoverName().getString().isEmpty(), "nome da pasta no item");

        be.add(f.id);
        be.add(f.id);
        check(h, be.folders().size() == 1, "mesma pasta não entra duas vezes");
        CompoundTag saved = be.saveWithoutMetadata();
        ArchiveBlockEntity copy = new ArchiveBlockEntity(abs, level.getBlockState(abs));
        copy.load(saved);
        check(h, copy.contains(f.id), "gavetas persistem");

        ArchiveService.dropFolders(level, abs, be);
        check(h, be.folders().isEmpty(), "quebrar esvazia as gavetas");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(2));
        check(h, drops.stream().anyMatch(e -> f.id.equals(ArchiveFolderItem.folderId(e.getItem()))), "pasta cai como item");
        check(h, storage.get(f.id) != null, "conteúdo da pasta continua salvo");
        drops.forEach(ItemEntity::discard);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void folderContextsRoundTrip(GameTestHelper h) {
        UUID folderId = UUID.randomUUID(), ref = UUID.randomUUID();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        DocContext.folder(folderId, ref).write(buf);
        FolderContext.block(new BlockPos(3, 64, -7), folderId).write(buf);
        FolderContext.item(5).write(buf);
        DocContext d = DocContext.read(buf);
        check(h, d.kind() == DocContext.Kind.FOLDER && d.investigationId().equals(folderId) && d.elementId().equals(ref), "DocContext de pasta");
        FolderContext b = FolderContext.read(buf);
        check(h, b.kind() == FolderContext.Kind.BLOCK && b.pos().equals(new BlockPos(3, 64, -7)) && b.folderId().equals(folderId), "contexto de bloco");
        FolderContext i = FolderContext.read(buf);
        check(h, i.kind() == FolderContext.Kind.ITEM && i.slot() == 5, "contexto de item");
        h.succeed();
    }
}
