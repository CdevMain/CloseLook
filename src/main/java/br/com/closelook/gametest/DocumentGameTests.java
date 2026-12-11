package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentCopyRecipe;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentSprite;
import br.com.closelook.document.DocumentState;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageStore;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Fase 5: criação, edição, permissões, revisões, cópias e linhagem, notas, imagens, receita e quadro. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class DocumentGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);

    private DocumentGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static DocumentStorage storage(GameTestHelper h) {
        try {
            return new DocumentStorage(Files.createTempDirectory("closelook-docs"));
        } catch (IOException e) {
            h.fail("pasta temporária: " + e);
            return null;
        }
    }

    private static Document create(GameTestHelper h, DocumentStorage s, Actor a, DocumentType t, String title) {
        DocResult r = DocumentManager.create(s, 100, a, t, title, null);
        check(h, r.ok(), "criação de " + t + " falhou: " + r.status());
        return r.document();
    }

    private static DocAccess owner(Document d) {
        return new DocAccess(d, true, true);
    }

    private static CompoundTag pageWithText(String text) {
        DocumentPage p = DocumentPage.blank();
        p.layers.add(DocumentLayer.text(text, 10, 10, 120, false));
        return p.save();
    }

    private static byte[] png(int w, int h) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, 0xFFFF0000);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY)
    public static void documentCreateAndLimits(GameTestHelper h) {
        DocumentStorage s = storage(h);
        for (DocumentType t : DocumentType.values()) {
            if (t == DocumentType.PHOTO) continue;
            if (!t.creatable()) {
                // Laudo só sai do analisador: jogador não cria.
                check(h, !DocumentManager.create(s, 100, ANA, t, "Falso", null).ok(), "jogador não cria " + t);
                continue;
            }
            Document d = create(h, s, ANA, t, "  Doc\u0007 " + t + "  ");
            check(h, d.pages().size() == 1 && d.revision() == 1 && d.state() == DocumentState.ORIGINAL, "documento novo de " + t);
            check(h, !d.title().contains("\u0007") && !d.title().startsWith(" "), "título saneado");
            check(h, d.pages().get(0).isNoteGroup() == t.isNotes(), "nota pequena nasce como grupo de notas");
        }
        check(h, DocumentManager.create(s, 100, ANA, DocumentType.PHOTO, "foto", null).status() == BoardStatus.INVALID,
                "fotografia sem imagem é recusada");
        check(h, DocumentManager.create(s, 6, ANA, DocumentType.CUSTOM, "x", null).status() == BoardStatus.LIMIT_REACHED,
                "limite de documentos por jogador");
        check(h, DocumentManager.create(s, 100, new Actor(UUID.randomUUID(), "X", false, true), DocumentType.CUSTOM, "x", null)
                .status() == BoardStatus.NO_PERMISSION, "jogador bloqueado não cria documentos");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentEditPermissionsAndConflict(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document d = create(h, s, ANA, DocumentType.PRINTED_PAGE, "Relatório");
        check(h, DocumentManager.canEdit(d, ANA, false), "dono edita");
        check(h, !DocumentManager.canEdit(d, BETO, false), "quem só tem o item lê, mas não edita");
        check(h, DocumentManager.canEdit(d, BETO, true), "MANAGE_DOCUMENTS no quadro permite editar");
        check(h, DocumentManager.canEdit(d, new Actor(UUID.randomUUID(), "DM", true, false), false), "administração edita");
        check(h, !DocumentManager.canEdit(d, new Actor(ANA.id(), "Ana", false, true), false), "bloqueio de edição vale até para o dono");

        DocAccess readOnly = new DocAccess(d, true, false);
        check(h, DocumentManager.savePage(s, readOnly, BETO, 0, d.revision(), pageWithText("x")).status() == BoardStatus.NO_PERMISSION,
                "sem edição a página não muda");
        int rev = d.revision();
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, rev, pageWithText("Primeira versão")).ok(), "dono salva");
        check(h, d.revision() == rev + 1 && d.pages().get(0).layers.get(0).text.equals("Primeira versão"), "revisão nova com o texto");
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, rev, pageWithText("Versão antiga")).status() == BoardStatus.CONFLICT,
                "salvar com revisão antiga gera conflito");
        check(h, d.pages().get(0).layers.get(0).text.equals("Primeira versão"), "o conflito não sobrescreve");
        check(h, DocumentManager.savePage(s, owner(d), ANA, 5, d.revision(), pageWithText("x")).status() == BoardStatus.INVALID,
                "página inexistente");
        check(h, DocumentManager.addPage(s, owner(d), ANA, 0, d.revision()).ok() && d.pages().size() == 2, "página adicionada");
        check(h, DocumentManager.movePage(s, owner(d), ANA, 0, 1, d.revision()).ok()
                && d.pages().get(1).layers.get(0).text.equals("Primeira versão"), "página movida");
        check(h, DocumentManager.removePage(s, owner(d), ANA, 0, d.revision()).ok() && d.pages().size() == 1, "página removida");
        check(h, DocumentManager.removePage(s, owner(d), ANA, 0, d.revision()).status() == BoardStatus.INVALID,
                "documento nunca fica sem páginas");
        Document photo = create(h, s, ANA, DocumentType.TORN_PAGE, "Rasgada");
        check(h, DocumentManager.addPage(s, owner(photo), ANA, 0, photo.revision()).status() == BoardStatus.LIMIT_REACHED,
                "página arrancada tem uma página só");
        check(h, DocumentManager.setTitle(s, owner(d), ANA, "Relatório final").ok() && d.title().equals("Relatório final"), "renomeado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentSanitizeLayers(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document d = create(h, s, ANA, DocumentType.HANDWRITTEN_PAGE, "Carta");
        DocumentPage p = DocumentPage.blank();
        DocumentLayer t = DocumentLayer.text("x".repeat(DocumentRules.MAX_TEXT + 100), 99999, -99999, 9999, true);
        t.scale = 50;
        t.opacity = -3;
        t.rotation = 540;
        p.layers.add(t);
        DocumentLayer censor = DocumentLayer.sprite(DocumentSprite.CENSOR, 20, 30);
        p.layers.add(censor);
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), p.save()).ok(), "página com camadas salva");
        DocumentLayer saved = d.pages().get(0).layers.get(0);
        check(h, saved.text.length() == DocumentRules.MAX_TEXT, "texto limitado");
        check(h, saved.x == d.type().pageWidth() * 2f && saved.y == -d.type().pageHeight(), "posição limitada");
        check(h, saved.scale == DocumentRules.MAX_SCALE && saved.opacity == DocumentRules.MIN_OPACITY && saved.rotation == 180,
                "escala, opacidade e rotação normalizadas");
        check(h, saved.width == DocumentRules.MAX_TEXT_WIDTH, "largura do texto limitada");
        check(h, d.pages().get(0).layers.get(1).sprite == DocumentSprite.CENSOR, "tarja fica em camada própria, texto preservado");

        DocumentPage many = DocumentPage.blank();
        for (int i = 0; i <= DocumentRules.MAX_LAYERS; i++) many.layers.add(DocumentLayer.sprite(DocumentSprite.DUST, 0, 0));
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), many.save()).status() == BoardStatus.INVALID,
                "camadas demais");
        DocumentPage big = DocumentPage.blank();
        for (int i = 0; i < 40; i++) big.layers.add(DocumentLayer.text("y".repeat(DocumentRules.MAX_TEXT), 0, 0, 100, false));
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), big.save()).status() == BoardStatus.INVALID,
                "página grande demais para a rede");
        DocumentPage img = DocumentPage.blank();
        img.layers.add(DocumentLayer.image("a".repeat(40), 0, 0, 50, 50));
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), img.save()).status() == BoardStatus.INVALID,
                "imagem desconhecida é recusada");
        CompoundTag badSprite = DocumentPage.blank().save();
        CompoundTag layer = DocumentLayer.sprite(DocumentSprite.INK, 0, 0).save();
        layer.putString("sprite", "NAO_EXISTE");
        badSprite.getList("layers", 10).add(layer);
        check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), badSprite).status() == BoardStatus.INVALID,
                "sprite desconhecido é recusado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentRevisionsAndRestore(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document d = create(h, s, ANA, DocumentType.CUSTOM, "Diário");
        for (int i = 1; i <= 25; i++)
            check(h, DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), pageWithText("versão " + i)).ok(), "salvamento " + i);
        check(h, d.revision() == 26, "26 revisões registradas");
        check(h, d.revisions().size() == DocumentRules.MAX_REVISIONS, "histórico limitado");
        check(h, d.revisions().get(0).number() == 1 && d.revisions().get(0).action().equals("created")
                && d.revisions().get(0).pages().get(0).layers.isEmpty(), "a revisão original é sempre preservada");
        int keep = d.revisions().get(5).number();
        String text = d.revisions().get(5).pages().get(0).layers.get(0).text;
        check(h, DocumentManager.restore(s, owner(d), ANA, keep).ok(), "restauração");
        check(h, d.pages().get(0).layers.get(0).text.equals(text) && d.revision() == 27
                && d.revisions().get(d.revisions().size() - 1).action().equals("restored"), "restaurar cria revisão nova");
        check(h, DocumentManager.restore(s, new DocAccess(d, true, false), BETO, 1).status() == BoardStatus.NO_PERMISSION,
                "restaurar exige edição");
        check(h, DocumentManager.restore(s, owner(d), ANA, 3).status() == BoardStatus.NOT_FOUND, "revisão descartada não existe");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentCopiesAreIndependent(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document original = create(h, s, ANA, DocumentType.PRINTED_PAGE, "Contrato");
        DocumentManager.savePage(s, owner(original), ANA, 0, original.revision(), pageWithText("cláusula 1"));
        DocResult c1 = DocumentManager.copy(s, 100, original, BETO);
        check(h, c1.ok(), "cópia criada");
        Document copy = c1.document();
        check(h, !copy.id().equals(original.id()) && copy.isOwner(BETO.id()), "cópia tem identidade e dono próprios");
        check(h, copy.state() == DocumentState.COPY && copy.revision() == 1 && copy.revisions().size() == 1,
                "cópia começa com histórico próprio");
        check(h, copy.pages().get(0).layers.get(0).text.equals("cláusula 1"), "cópia preserva o conteúdo");
        check(h, copy.lineage().parent().equals(original.id()) && copy.lineage().root().equals(original.id())
                && copy.lineage().generation() == 1 && copy.lineage().sourceRevision() == original.revision(), "linhagem da cópia");

        DocumentManager.savePage(s, owner(copy), BETO, 0, copy.revision(), pageWithText("cláusula adulterada"));
        check(h, copy.state() == DocumentState.ALTERED_COPY, "cópia alterada");
        check(h, original.pages().get(0).layers.get(0).text.equals("cláusula 1"), "alterar a cópia não altera o original");
        DocumentManager.savePage(s, owner(original), ANA, 0, original.revision(), pageWithText("cláusula 2"));
        check(h, copy.pages().get(0).layers.get(0).text.equals("cláusula adulterada"), "alterar o original não altera a cópia");
        check(h, copy.pages().get(0) != original.pages().get(0), "páginas não são compartilhadas");

        Document copy2 = DocumentManager.copy(s, 100, copy, ANA).document();
        check(h, copy2.lineage().parent().equals(copy.id()) && copy2.lineage().root().equals(original.id())
                && copy2.lineage().generation() == 2, "cópia de cópia aponta para a origem e para o original");
        check(h, copy2.pages().get(0).layers.get(0).text.equals("cláusula adulterada"), "cópia copia o estado atual da fonte");
        check(h, s.childrenOf(original.id()).size() == 1 && s.childrenOf(copy.id()).size() == 1, "consulta de cópias diretas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentNoteGroups(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document notes = create(h, s, ANA, DocumentType.SMALL_NOTE, "Lembretes");
        check(h, notes.pages().get(0).notes == 1, "grupo começa com uma nota");
        for (int i = 2; i <= DocumentRules.MAX_NOTES; i++)
            check(h, DocumentManager.addNote(s, owner(notes), ANA, 0, notes.revision()).ok(), "nota " + i + " adicionada");
        check(h, DocumentManager.addNote(s, owner(notes), ANA, 0, notes.revision()).status() == BoardStatus.LIMIT_REACHED,
                "no máximo quatro notas por página");
        DocumentPage p = notes.pages().get(0).copy();
        DocumentLayer l = DocumentLayer.text("nota 4", 4, 4, 70, true);
        l.slot = 9;
        p.layers.add(l);
        DocumentManager.savePage(s, owner(notes), ANA, 0, notes.revision(), p.save());
        check(h, notes.pages().get(0).layers.get(0).slot == 3, "camada presa a uma nota existente");
        Document plain = create(h, s, ANA, DocumentType.PRINTED_PAGE, "Pasta");
        check(h, DocumentManager.addNote(s, owner(plain), ANA, 0, plain.revision()).status() == BoardStatus.INVALID,
                "página comum não é grupo de notas");

        Document dossier = create(h, s, BETO, DocumentType.CUSTOM, "Dossiê");
        check(h, DocumentManager.insertPage(s, new DocAccess(notes, true, false), new DocAccess(dossier, true, false), BETO, 0)
                .status() == BoardStatus.NO_PERMISSION, "inserir exige edição do destino");
        check(h, DocumentManager.insertPage(s, new DocAccess(notes, true, false), owner(dossier), BETO, 0).ok(), "grupo inserido");
        check(h, dossier.pages().size() == 2 && dossier.pages().get(1).notes == 4
                && dossier.pages().get(1).layers.get(0).text.equals("nota 4"), "grupo vira uma página do documento");
        check(h, DocumentManager.insertPage(s, owner(dossier), owner(notes), ANA, 0).status() == BoardStatus.INVALID,
                "nota pequena não recebe páginas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentPersistence(GameTestHelper h) throws IOException {
        Path dir = Files.createTempDirectory("closelook-persist");
        DocumentStorage s = new DocumentStorage(dir);
        Document d = create(h, s, ANA, DocumentType.HANDWRITTEN_PAGE, "Persistente");
        DocumentPage p = DocumentPage.blank();
        DocumentLayer t = DocumentLayer.text("conteúdo", 5, 6, 90, true);
        t.bold = true;
        t.align = 2;
        t.rotation = -12;
        p.layers.add(t);
        p.layers.add(DocumentLayer.sprite(DocumentSprite.COFFEE, 30, 40));
        p.crumpled = true;
        DocumentManager.savePage(s, owner(d), ANA, 0, d.revision(), p.save());
        Document copy = DocumentManager.copy(s, 100, d, BETO).document();
        ImageStore.Prepared img;
        try {
            img = ImageStore.prepare(png(8, 8));
        } catch (ImageStore.ImageException e) {
            h.fail("png válido recusado");
            return;
        }
        s.storeImage(img, ANA.id(), 1L);
        CompoundTag index = s.save(new CompoundTag());
        check(h, Files.exists(dir.resolve("documents").resolve(d.id() + ".dat")), "documento gravado em arquivo próprio");

        DocumentStorage loaded = DocumentStorage.load(index, dir);
        Document ld = loaded.get(d.id());
        check(h, ld != null && ld.title().equals("Persistente") && ld.revision() == d.revision()
                && ld.revisions().size() == d.revisions().size(), "documento e revisões recarregados");
        DocumentPage lp = ld.pages().get(0);
        DocumentLayer lt = lp.layers.get(0);
        check(h, lp.crumpled && lt.bold && lt.align == 2 && lt.rotation == -12 && lt.handwriting && lt.text.equals("conteúdo"),
                "formatação e aparência preservadas");
        check(h, lp.layers.get(1).sprite == DocumentSprite.COFFEE, "sprite preservado");
        Document lc = loaded.get(copy.id());
        check(h, lc.lineage() != null && lc.lineage().parent().equals(d.id()) && lc.state() == DocumentState.COPY, "linhagem persistida");
        check(h, loaded.image(img.hash()) != null && loaded.readImage(img.hash()).length == img.png().length, "imagem persistida");
        check(h, loaded.countOwnedBy(BETO.id()) == 1 && loaded.childrenOf(d.id()).size() == 1, "índice persistido");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentImages(GameTestHelper h) throws IOException {
        DocumentStorage s = storage(h);
        ImageStore.Prepared a;
        try {
            a = ImageStore.prepare(png(32, 16));
        } catch (ImageStore.ImageException e) {
            h.fail("png válido recusado: " + e.problem);
            return;
        }
        check(h, a.width() == 32 && a.height() == 16 && DocumentRules.validHash(a.hash()), "png validado e identificado pelo hash");
        expectProblem(h, new byte[]{1, 2, 3, 4, 5, 6, 7, 8, 9}, ImageStore.Problem.BAD_FORMAT, "lixo");
        expectProblem(h, png(ImageStore.MAX_DIMENSION + 1, 4), ImageStore.Problem.TOO_BIG_DIMENSIONS, "dimensão");
        expectProblem(h, new byte[ImageStore.MAX_UPLOAD_BYTES + 1], ImageStore.Problem.TOO_LARGE, "tamanho");
        s.storeImage(a, ANA.id(), 1L);
        s.storeImage(a, BETO.id(), 2L);
        check(h, s.image(a.hash()).uploader().equals(ANA.id()) && s.imagesUploadedBy(BETO.id()) == 0, "mesma imagem não duplica");

        check(h, DocumentManager.create(s, 100, BETO, DocumentType.PHOTO, "foto", a.hash()).status() == BoardStatus.INVALID,
                "não se usa imagem enviada por outro jogador");
        DocResult photo = DocumentManager.create(s, 100, ANA, DocumentType.PHOTO, "Cena", a.hash());
        check(h, photo.ok() && photo.document().pages().get(0).layers.get(0).image.equals(a.hash()), "fotografia criada com a imagem");
        Document copy = DocumentManager.copy(s, 100, photo.document(), BETO).document();
        check(h, DocumentManager.imageAllowed(s, copy, BETO, a.hash()), "a imagem já presente no documento pode ser reposicionada");
        h.succeed();
    }

    private static void expectProblem(GameTestHelper h, byte[] data, ImageStore.Problem expected, String what) {
        try {
            ImageStore.prepare(data);
            h.fail("imagem inválida aceita (" + what + ")");
        } catch (ImageStore.ImageException e) {
            check(h, e.problem == expected, what + ": esperado " + expected + ", veio " + e.problem);
        }
    }

    @GameTest(template = EMPTY)
    public static void documentCopyRecipe(GameTestHelper h) {
        DocumentStorage s = storage(h);
        Document d = create(h, s, ANA, DocumentType.PRINTED_PAGE, "Mapa");
        ItemStack docItem = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(docItem, d);
        Player player = h.makeMockPlayer();
        TransientCraftingContainer grid = new TransientCraftingContainer(new CraftingMenu(0, player.getInventory()), 3, 3);
        DocumentCopyRecipe recipe = new DocumentCopyRecipe(CloseLook.id("document_copy"), CraftingBookCategory.MISC);
        grid.setItem(0, docItem);
        grid.setItem(1, new ItemStack(Items.PAPER));
        check(h, !recipe.matches(grid, h.getLevel()), "falta tinta");
        grid.setItem(2, new ItemStack(Items.INK_SAC));
        check(h, recipe.matches(grid, h.getLevel()), "documento + papel + tinta");
        ItemStack result = recipe.assemble(grid, h.getLevel().registryAccess());
        check(h, d.id().equals(DocumentItem.pendingCopyOf(result)) && DocumentItem.documentId(result) == null, "resultado é cópia pendente");
        check(h, recipe.getRemainingItems(grid).get(0).is(ModItems.DOCUMENT.get())
                && d.id().equals(DocumentItem.documentId(recipe.getRemainingItems(grid).get(0))), "o original volta para a grade");
        grid.setItem(3, new ItemStack(ModItems.DOCUMENT.get()));
        check(h, !recipe.matches(grid, h.getLevel()), "papel em branco extra impede a receita");
        grid.setItem(3, ItemStack.EMPTY);
        grid.setItem(0, new ItemStack(ModItems.DOCUMENT.get()));
        check(h, !recipe.matches(grid, h.getLevel()), "papel em branco não é copiado");

        DocResult r = DocumentManager.materializeCopy(s, 100, result, BETO);
        UUID copyId = DocumentItem.documentId(result);
        check(h, r.ok() && copyId != null && !copyId.equals(d.id()) && DocumentItem.pendingCopyOf(result) == null,
                "cópia recebe identidade própria");
        check(h, s.get(copyId).lineage().parent().equals(d.id()), "cópia registra a origem");
        ItemStack orphan = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.markPendingCopy(orphan, docItem);
        check(h, DocumentManager.materializeCopy(s, 0, orphan, BETO).status() == BoardStatus.LIMIT_REACHED
                && DocumentItem.isBlank(orphan), "sem limite disponível a cópia vira papel em branco");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void documentBoardAttachment(GameTestHelper h) {
        DocumentStorage docs = storage(h);
        InvestigationStorage s = new InvestigationStorage();
        Investigation inv = InvestigationManager.create(s, 4, ANA.id(), "Ana", "Caso", "").investigation();
        UUID rd = UUID.randomUUID();
        inv.members().put(BETO.id(), new InvestigationMember(BETO.id(), "Beto", InvestigationRole.EDITOR, 0L, ANA.id()));
        inv.members().put(rd, new InvestigationMember(rd, "Leitor", InvestigationRole.READER, 0L, ANA.id()));
        Document photoLike = create(h, docs, BETO, DocumentType.HANDWRITTEN_PAGE, "Bilhete");
        check(h, BoardManager.addDocument(s, 256, inv, new Actor(rd, "Leitor", false, false), 0, 0, photoLike).status()
                == BoardStatus.NO_PERMISSION, "leitor não anexa documentos");
        var r = BoardManager.addDocument(s, 256, inv, BETO, 10, 20, photoLike);
        check(h, r.status() == BoardStatus.OK, "editor anexa (ATTACH_DOCUMENTS)");
        InvestigationElement e = r.delta().elements.get(0);
        check(h, e.type() == ElementType.PAGE && photoLike.id().equals(BoardRules.documentId(e)), "elemento referencia o documento");
        check(h, e.width() == BoardRules.DOC_COMPACT_W && e.displayMode() == InvestigationElement.DisplayMode.COMPACT,
                "documento entra em modo compacto");
        check(h, BoardManager.addDocument(s, 256, inv, BETO, 0, 0, photoLike).status() == BoardStatus.INVALID,
                "o mesmo documento não é anexado duas vezes");
        check(h, BoardManager.setDisplayMode(s, inv, BETO, e.id(), InvestigationElement.DisplayMode.FIXED).status() == BoardStatus.OK
                && e.width() == BoardRules.DOC_FIXED_W && e.height() == BoardRules.DOC_FIXED_H, "modo fixo salva tamanho maior");

        DocumentManager.setTitle(docs, owner(photoLike), BETO, "Bilhete rasgado");
        DocumentManager.savePage(docs, owner(photoLike), BETO, 0, photoLike.revision(), pageWithText("me encontre às 9"));
        var deltas = BoardManager.syncDocument(s, photoLike);
        BoardDelta delta = deltas.get(inv.id());
        check(h, delta != null && delta.elements.contains(e), "alteração do documento chega ao quadro");
        check(h, e.title().equals("Bilhete rasgado") && BoardRules.documentRevision(e) == photoLike.revision(),
                "título e revisão do elemento atualizados");
        check(h, BoardManager.syncDocument(s, photoLike).isEmpty(), "sem mudança, nada é reenviado");
        check(h, BoardManager.edit(s, inv, BETO, e.id(), e.version(), "Outro nome", "", 0, "provas").status() == BoardStatus.OK
                && e.title().equals("Bilhete rasgado") && e.category().equals("provas"), "no quadro só a categoria muda, o título é do documento");
        h.succeed();
    }
}
