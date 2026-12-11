package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharAccess;
import br.com.closelook.character.CharResult;
import br.com.closelook.character.CharacterKind;
import br.com.closelook.character.CharacterRules;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStatus;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.compat.BookContent;
import br.com.closelook.compat.CompatLevel;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.CharacterManager;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.ExternalImport;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.document.DocAccess;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentRules;
import br.com.closelook.document.DocumentSource;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageStore;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/** Fase 6: fichas de personagens, adaptadores de livros/câmeras e importação para o quadro. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class CharacterGameTests {
    private static final String EMPTY = "empty";
    private static final Actor ANA = new Actor(UUID.randomUUID(), "Ana", false, false);
    private static final Actor BETO = new Actor(UUID.randomUUID(), "Beto", false, false);

    private CharacterGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static DocumentStorage docs(GameTestHelper h) {
        try {
            return new DocumentStorage(Files.createTempDirectory("closelook-p6"));
        } catch (IOException e) {
            h.fail("pasta temporária: " + e);
            return null;
        }
    }

    private static byte[] png(int w, int h, int rgb) {
        try {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, rgb);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ItemStack writtenBook(String title, String author, String... pages) {
        ItemStack s = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag t = s.getOrCreateTag();
        t.putString("title", title);
        t.putString("author", author);
        ListTag l = new ListTag();
        for (String p : pages) l.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(p))));
        t.put("pages", l);
        return s;
    }

    private static CharacterSheet sheet(GameTestHelper h, CharacterStorage s, Actor a, String name) {
        CharResult r = CharacterManager.create(s, 100, a, CharacterKind.SUSPECT, name);
        check(h, r.ok(), "criação da ficha " + name + ": " + r.status());
        return r.sheet();
    }

    private static CharAccess own(CharacterSheet c) {
        return new CharAccess(c, true, true);
    }

    @GameTest(template = EMPTY)
    public static void compatAdapters(GameTestHelper h) {
        ItemStack book = writtenBook("Diário", "Clara", "Primeira página", "Segunda página");
        var a = CompatRegistry.book(book);
        check(h, a != null && a.level() == CompatLevel.NATIVE, "livro escrito é integração nativa");
        BookContent c = CompatRegistry.readBook(a, book);
        check(h, c.title().equals("Diário") && c.author().equals("Clara") && c.pages().equals(List.of("Primeira página", "Segunda página"))
                && c.rawPages().size() == 2, "conteúdo do livro escrito lido e convertido para texto");

        ItemStack writable = new ItemStack(Items.WRITABLE_BOOK);
        ListTag wp = new ListTag();
        wp.add(StringTag.valueOf("rascunho"));
        writable.getOrCreateTag().put("pages", wp);
        BookContent wc = CompatRegistry.readBook(CompatRegistry.book(writable), writable);
        check(h, wc.pages().get(0).equals("rascunho") && wc.rawPages().size() == 1, "livro e pena lido");

        ItemStack modBook = new ItemStack(Items.PAPER);
        ListTag mp = new ListTag();
        mp.add(StringTag.valueOf("texto de outro mod"));
        modBook.getOrCreateTag().put("pages", mp);
        var g = CompatRegistry.book(modBook);
        check(h, g != null && g.level() == CompatLevel.GENERIC
                && CompatRegistry.readBook(g, modBook).pages().get(0).equals("texto de outro mod"), "leitura genérica de livro");

        ItemStack photo = new ItemStack(Items.MAP);
        CompoundTag inner = new CompoundTag();
        inner.put("image", new ByteArrayTag(png(4, 4, 0xFF00FF00)));
        photo.getOrCreateTag().put("frame", inner);
        var p = CompatRegistry.photo(photo);
        check(h, p != null && p.level() == CompatLevel.GENERIC && CompatRegistry.readPhoto(p, photo) != null, "foto com PNG no NBT reconhecida");

        check(h, !CompatRegistry.isExternal(new ItemStack(Items.STONE)), "item comum não é suportado");
        check(h, CompatRegistry.level(new ItemStack(Items.STONE)) == CompatLevel.UNSUPPORTED, "nível 'não suportado'");
        check(h, !CompatRegistry.isExternal(new ItemStack(Items.BOOK)), "livro vazio não tem conteúdo legível");
        ItemStack ownDoc = new ItemStack(ModItems.DOCUMENT.get());
        ownDoc.getOrCreateTag().put("pages", mp.copy());
        check(h, !CompatRegistry.isExternal(ownDoc), "itens do próprio Close Look não passam pelos adaptadores");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void bookImportReadOnlyAndCopies(GameTestHelper h) {
        DocumentStorage s = docs(h);
        ItemStack book = writtenBook("Relato", "Davi", "a".repeat(DocumentRules.MAX_TEXT + 10), "fim");
        BookContent c = CompatRegistry.readBook(CompatRegistry.book(book), book);
        CompoundTag stored = book.save(new CompoundTag());
        DocResult r = ExternalImport.importBook(s, 100, ANA, c, "minecraft:book", CompatLevel.NATIVE, "minecraft:written_book", stored, false);
        check(h, r.ok(), "livro importado");
        Document d = r.document();
        check(h, d.type() == DocumentType.BOOK && d.pages().size() == 3, "página longa dividida");
        check(h, d.source() != null && d.source().kind() == DocumentSource.Kind.BOOK && d.source().rawPages().size() == 2
                && d.source().author().equals("Davi") && d.source().storedItem() != null, "origem registrada com o item transferido");
        check(h, !DocumentManager.canEdit(d, ANA, true) && !DocumentManager.canEdit(d, new Actor(UUID.randomUUID(), "DM", true, false), false),
                "livro importado é só leitura, até para dono e administração");

        check(h, ExternalImport.retrieveItem(s, d, BETO, false) == null, "quem não gerencia não retira o item");
        CompoundTag back = ExternalImport.retrieveItem(s, d, BETO, true);
        check(h, back != null && ItemStack.of(back).is(Items.WRITTEN_BOOK) && d.source().storedItem() == null,
                "MANAGE_DOCUMENTS retira o item; o registro continua");
        check(h, ExternalImport.retrieveItem(s, d, ANA, false) == null, "item já retirado");

        DocResult copy = DocumentManager.copy(s, 100, d, BETO);
        check(h, copy.ok() && copy.document().source() == null && DocumentManager.canEdit(copy.document(), BETO, false),
                "cópia na bancada vira documento editável");
        DocResult editable = ExternalImport.importBook(s, 100, ANA, c, "minecraft:book", CompatLevel.NATIVE, "minecraft:written_book", null, true);
        check(h, editable.ok() && editable.document().source() == null && DocumentManager.canEdit(editable.document(), ANA, false),
                "ação Copiar gera documento editável");
        check(h, ExternalImport.importBook(s, 0, ANA, c, "x", CompatLevel.GENERIC, "x", null, false).status() == BoardStatus.LIMIT_REACHED,
                "importar respeita o limite de documentos");
        check(h, ExternalImport.importBook(s, 100, new Actor(UUID.randomUUID(), "X", false, true), c, "x", CompatLevel.GENERIC, "x", null, false)
                .status() == BoardStatus.NO_PERMISSION, "jogador bloqueado não importa");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void photoImport(GameTestHelper h) {
        DocumentStorage s = docs(h);
        DocResult r = ExternalImport.importPhoto(s, 100, ANA, png(16, 12, 0xFF112233), "Foto da cena", "closelook:embedded_png",
                CompatLevel.GENERIC, "camera:photo", null, false);
        check(h, r.ok() && r.document().type() == DocumentType.PHOTO, "fotografia de câmera importada");
        String hash = r.document().pages().get(0).layers.get(0).image;
        check(h, s.image(hash) != null && s.image(hash).width() == 16, "imagem validada e guardada");
        check(h, DocumentManager.canEdit(r.document(), ANA, false), "fotografia importada aceita legenda/edição");
        check(h, ExternalImport.importPhoto(s, 100, ANA, new byte[]{1, 2, 3}, "x", "a", CompatLevel.GENERIC, "x", null, false).status()
                == BoardStatus.INVALID, "dados que não são PNG são recusados");
        check(h, ExternalImport.importPhoto(s, 100, ANA, png(ImageStore.MAX_DIMENSION + 1, 2, 0), "x", "a", CompatLevel.GENERIC, "x", null, false)
                .status() == BoardStatus.INVALID, "imagem grande demais recusada");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void characterSheetEditing(GameTestHelper h) {
        CharacterStorage s = new CharacterStorage();
        DocumentStorage d = docs(h);
        CharacterSheet c = sheet(h, s, ANA, "  Felipe\u0007 ");
        check(h, c.name.equals("Felipe") && c.kind == CharacterKind.SUSPECT && c.status == CharacterStatus.UNKNOWN, "ficha nova");
        check(h, CharacterManager.create(s, 100, ANA, CharacterKind.VICTIM, "   ").status() == BoardStatus.INVALID, "nome obrigatório");
        check(h, CharacterManager.create(s, 1, ANA, CharacterKind.VICTIM, "Outro").status() == BoardStatus.LIMIT_REACHED, "limite por jogador");
        check(h, CharacterManager.canEdit(c, ANA, false) && !CharacterManager.canEdit(c, BETO, false) && CharacterManager.canEdit(c, BETO, true),
                "edita o dono ou MANAGE_DOCUMENTS");

        CompoundTag f = c.fields();
        f.putString("age", "34");
        f.putString("gender", "masculino");
        f.putString("status", "MISSING");
        f.putString("kind", "WITNESS");
        f.putString("description", "Alto,\nusa óculos");
        f.putString("notes", "x".repeat(CharacterRules.MAX_NOTES + 50));
        f.putString("occupation", "Bibliotecário");
        f.putString("customId", "T-07");
        f.putString("nicknames", "Lipe");
        f.putString("lastLocation", "Biblioteca");
        f.putString("photo", "b".repeat(40));
        int rev = c.revision;
        check(h, CharacterManager.update(s, d, new CharAccess(c, true, false), BETO, rev, f).status() == BoardStatus.NO_PERMISSION,
                "leitor não edita");
        check(h, CharacterManager.update(s, d, own(c), ANA, rev, f).ok(), "dono salva");
        check(h, c.age.equals("34") && c.status == CharacterStatus.MISSING && c.kind == CharacterKind.WITNESS
                && c.description.equals("Alto,\nusa óculos") && c.notes.length() == CharacterRules.MAX_NOTES
                && c.customId.equals("T-07") && c.lastLocation.equals("Biblioteca"), "campos salvos e limitados");
        check(h, c.photo.isEmpty(), "foto com imagem inexistente é ignorada");
        check(h, CharacterManager.update(s, d, own(c), ANA, rev, f).status() == BoardStatus.CONFLICT, "revisão antiga gera conflito");

        ImageStore.Prepared img;
        try {
            img = ImageStore.prepare(png(8, 8, 0xFF445566));
            d.storeImage(img, ANA.id(), 1L);
        } catch (Exception e) {
            h.fail("imagem de teste: " + e);
            return;
        }
        CompoundTag g = c.fields();
        g.putString("photo", img.hash());
        check(h, CharacterManager.update(s, d, own(c), BETO, c.revision, g).ok() && c.photo.isEmpty(),
                "não se usa imagem enviada por outra pessoa como foto");
        check(h, CharacterManager.update(s, d, own(c), ANA, c.revision, g).ok() && c.photo.equals(img.hash()), "foto definida");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void characterRelationsAndLinks(GameTestHelper h) {
        CharacterStorage s = new CharacterStorage();
        DocumentStorage d = docs(h);
        CharacterSheet felipe = sheet(h, s, ANA, "Felipe"), clara = sheet(h, s, ANA, "Clara");
        check(h, CharacterManager.addRelation(s, own(felipe), clara, "irmã").ok()
                && felipe.relations.get(0).label().equals("irmã"), "relação criada");
        check(h, CharacterManager.addRelation(s, own(felipe), clara, "sócia").ok() && felipe.relations.size() == 1
                && felipe.relations.get(0).label().equals("sócia"), "relação repetida só troca o rótulo");
        check(h, CharacterManager.addRelation(s, own(felipe), felipe, "eu").status() == BoardStatus.INVALID, "sem relação consigo mesmo");
        check(h, CharacterManager.addRelation(s, new CharAccess(felipe, true, false), clara, "x").status() == BoardStatus.NO_PERMISSION,
                "relação exige edição");
        for (int i = 0; i < CharacterRules.MAX_RELATIONS - 1; i++)
            CharacterManager.addRelation(s, own(felipe), sheet(h, s, ANA, "P" + i), "x");
        check(h, CharacterManager.addRelation(s, own(felipe), sheet(h, s, BETO, "Extra"), "x").status() == BoardStatus.LIMIT_REACHED,
                "limite de relações");
        check(h, CharacterManager.removeRelation(s, own(felipe), clara.id).ok() && felipe.relations.size() == CharacterRules.MAX_RELATIONS - 1,
                "relação removida");

        Document carta = DocumentManager.create(d, 100, ANA, DocumentType.HANDWRITTEN_PAGE, "Carta", null).document();
        DocResult photo = ExternalImport.importPhoto(d, 100, ANA, png(6, 6, 0xFF778899), "Retrato", "a", CompatLevel.GENERIC, "x", null, false);
        check(h, CharacterManager.linkDocument(s, own(clara), carta).ok() && CharacterManager.linkDocument(s, own(clara), photo.document()).ok(),
                "documento e fotografia vinculados");
        check(h, CharacterManager.linkDocument(s, own(clara), carta).status() == BoardStatus.INVALID, "vínculo repetido recusado");
        check(h, CharacterManager.photoFromDocument(s, own(clara), carta).status() == BoardStatus.INVALID, "carta não serve como foto");
        check(h, CharacterManager.photoFromDocument(s, own(clara), photo.document()).ok()
                && clara.photo.equals(photo.document().pages().get(0).layers.get(0).image), "fotografia vinculada vira a foto da ficha");
        check(h, CharacterManager.references(clara, clara.photo), "quem lê a ficha pode baixar a foto dela");
        check(h, CharacterManager.unlinkDocument(s, own(clara), carta.id()).ok() && clara.documents.size() == 1, "vínculo removido");

        CharacterStorage loaded = CharacterStorage.load(s.save(new CompoundTag()));
        CharacterSheet lc = loaded.get(clara.id);
        check(h, lc != null && lc.photo.equals(clara.photo) && lc.documents.size() == 1 && lc.revision == clara.revision
                && loaded.get(felipe.id).relations.size() == felipe.relations.size(), "fichas persistidas");

        ItemStack item = new ItemStack(ModItems.CHARACTER_SHEET.get(), 3);
        check(h, CharacterSheetItem.isBlank(item) && item.getMaxStackSize() == 16, "ficha em branco empilha");
        ItemStack one = item.split(1);
        CharacterSheetItem.bind(one, clara);
        check(h, clara.id.equals(CharacterSheetItem.sheetId(one)) && one.getMaxStackSize() == 1, "ficha preenchida não empilha");
        check(h, CharacterSheetItem.sheetId(new ItemStack(ModItems.DOCUMENT.get())) == null && !DocumentItem.isDocument(one),
                "ficha e documento são itens distintos");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void characterOnBoard(GameTestHelper h) {
        CharacterStorage chars = new CharacterStorage();
        InvestigationStorage s = new InvestigationStorage();
        Investigation inv = InvestigationManager.create(s, 4, ANA.id(), "Ana", "Caso", "").investigation();
        UUID rd = UUID.randomUUID();
        inv.members().put(BETO.id(), new InvestigationMember(BETO.id(), "Beto", InvestigationRole.EDITOR, 0L, ANA.id()));
        inv.members().put(rd, new InvestigationMember(rd, "Leitor", InvestigationRole.READER, 0L, ANA.id()));
        CharacterSheet c = sheet(h, chars, BETO, "Testemunha X");
        check(h, BoardManager.addCharacter(s, 256, inv, new Actor(rd, "Leitor", false, false), 0, 0, c).status() == BoardStatus.NO_PERMISSION,
                "leitor não adiciona fichas");
        var r = BoardManager.addCharacter(s, 256, inv, BETO, 5, 5, c);
        check(h, r.status() == BoardStatus.OK, "ficha no quadro");
        InvestigationElement e = r.delta().elements.get(0);
        check(h, e.type() == ElementType.CHARACTER && c.id.equals(BoardRules.characterId(e)) && e.width() == BoardRules.CHAR_COMPACT_W,
                "elemento de ficha em miniatura");
        check(h, BoardManager.addCharacter(s, 256, inv, BETO, 0, 0, c).status() == BoardStatus.INVALID, "uma vez por quadro");
        check(h, BoardManager.setDisplayMode(s, inv, BETO, e.id(), InvestigationElement.DisplayMode.FIXED).status() == BoardStatus.OK
                && e.width() == BoardRules.CHAR_FIXED_W, "ampliação (modo fixo)");
        c.status = CharacterStatus.DECEASED;
        c.name = "Testemunha Y";
        c.touch(2L);
        var deltas = BoardManager.syncCharacter(s, c);
        check(h, deltas.containsKey(inv.id()) && e.title().equals("Testemunha Y")
                && e.data().getString(BoardRules.CHAR_STATUS).equals("DECEASED"), "alteração da ficha chega ao quadro");
        check(h, BoardManager.syncCharacter(s, c).isEmpty(), "sem mudança, nada é reenviado");
        Document other = DocumentManager.create(docs(h), 10, BETO, DocumentType.CUSTOM, "Doc", null).document();
        var doc = BoardManager.addDocument(s, 256, inv, BETO, 100, 0, other);
        check(h, BoardManager.addRelation(s, 256, inv, BETO, e.id(), doc.delta().elements.get(0).id(), 0xC0392B, "SOLID", "cita", "").status()
                == BoardStatus.OK, "fichas aceitam conexões no quadro");
        h.succeed();
    }
}
