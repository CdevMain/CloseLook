package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.block.BookShelfBlock;
import br.com.closelook.block.BookShelfBlockEntity;
import br.com.closelook.block.LabAnalyzerBlockEntity;
import br.com.closelook.book.Book;
import br.com.closelook.book.BookBlock;
import br.com.closelook.book.BookMark;
import br.com.closelook.book.BookStorage;
import br.com.closelook.book.Gutenberg;
import br.com.closelook.book.GutenbergParser;
import br.com.closelook.core.BookService;
import br.com.closelook.core.DeskTools;
import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.DocumentService;
import br.com.closelook.core.SharingManager;
import br.com.closelook.network.DocContext;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.entity.TablewareActions;
import br.com.closelook.item.DeskItem;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LabReportItem;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.lab.CentrifugeBlockEntity;
import br.com.closelook.lab.Lab;
import br.com.closelook.lab.MicroscopeBlockEntity;
import br.com.closelook.lab.Reaction;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.StripTest;
import br.com.closelook.lab.TestStripItem;
import br.com.closelook.lab.Virus;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.registry.ModEntities;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import br.com.closelook.world.Washing;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Livros importados, folhas arrancadas, objetos de mesa, prato arrumado e laboratório. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class DeskLabGameTests {
    private static final String EMPTY = "empty";

    private DeskLabGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    /** Jogador de servidor sem conexão, parado no teste. */
    private static ServerPlayer player(GameTestHelper h, String name) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        p.getInventory().clearContent();
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.setPos(at.x, at.y, at.z);
        return p;
    }

    private static int count(Player p, Item item) {
        return p.getInventory().countItem(item);
    }

    private static PlacedCassetteEntity put(GameTestHelper h, ItemStack s, double x, double z) {
        PlacedCassetteEntity e = new PlacedCassetteEntity(ModEntities.PLACED_CASSETTE.get(), h.getLevel());
        e.setStack(s);
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        e.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(e);
        return e;
    }

    private static ItemStack desk(DeskItem.Kind k) {
        return new ItemStack(ModItems.DESK_ITEMS.get(k).get());
    }

    // ------------------------------------------------------------------ livros

    private static byte[] image(int w, int h, int rgb) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) img.setRGB(x, y, rgb + x * 3 + y);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static final String HTML = """
            <!DOCTYPE html><html lang="en"><head><title>The Test Book | Project Gutenberg</title>
            <meta name="dc.title" content="The Test Book"><meta name="dc.creator" content="Doe, Jane">
            <style>.pagenum {position:absolute;}</style></head><body>
            <section class="pg-boilerplate pgheader" id="pg-header">The Project Gutenberg eBook of The Test Book</section>
            <div class="figcenter"><img src="images/cover.jpg" alt="cover" id="coverpage"></div>
            <h1>The Test Book</h1>
            <p><span class="pagenum" id="Page_1">[1]</span>First page with <b>bold</b> and <i>italic</i> words in the text.</p>
            <div class="figcenter"><img src="images/i_one.jpg" alt="one"></div>
            <p><span class="pagenum" id="Page_2">[2]</span>Second page has other words.</p>
            <p><span class="pagenum" id="Page_3">[3]</span>Third page closes the story.</p>
            <section class="pg-boilerplate pgfooter" id="pg-footer">END OF THE PROJECT GUTENBERG EBOOK</section></body></html>""";

    private static final Gutenberg.Source FAKE = (url, max) -> {
        if (url.endsWith("-images.html")) return HTML.getBytes(StandardCharsets.UTF_8);
        if (url.endsWith("cover.jpg")) return image(60, 90, 0x803020);
        if (url.endsWith("i_one.jpg")) return image(80, 40, 0x305080);
        throw new IOException("não existe: " + url);
    };

    private static Book.Content sample(GameTestHelper h, int count) {
        try {
            GutenbergParser.Parsed b = GutenbergParser.parse(Gutenberg.html(FAKE, 99));
            return BookService.build(BookStorage.get(h.getLevel().getServer()), FAKE, 99, b, count <= 0 ? b.pages.size() : b.countUpTo("" + count), (a, c) -> {
            });
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String textOf(br.com.closelook.book.BookPage p) {
        StringBuilder b = new StringBuilder();
        for (BookBlock x : p.blocks) b.append(x.text).append('\n');
        return b.toString();
    }

    private static int pageWith(Book.Content c, String words) {
        for (int i = 0; i < c.pages.size(); i++) if (textOf(c.pages.get(i)).contains(words)) return i;
        return -1;
    }

    @GameTest(template = EMPTY)
    public static void gutenbergLinksAndImport(GameTestHelper h) {
        for (String ok : new String[]{"https://www.gutenberg.org/cache/epub/80012/pg80012-images.html", "https://www.gutenberg.org/ebooks/80012",
                "gutenberg.org/ebooks/80012.html.images", "http://www.gutenberg.org/files/80012/80012-h/80012-h.htm", " https://gutenberg.org/ebooks/80012 "})
            check(h, Gutenberg.bookId(ok) == 80012, "link aceito: " + ok);
        for (String no : new String[]{"https://example.com/ebooks/80012", "https://www.gutenberg.org.evil.com/ebooks/80012", "", "80012", "https://www.gutenberg.org/about/"})
            check(h, Gutenberg.bookId(no) == 0, "link recusado: " + no);
        check(h, Gutenberg.imageUrl(99, "../98/x.jpg") == null && Gutenberg.imageUrl(99, "//evil.com/x.jpg") == null && Gutenberg.imageUrl(99, "images/a.jpg") != null,
                "imagem só da pasta do livro");
        Book.Content c = sample(h, 0);
        check(h, c.title.equals("The Test Book") && c.author.contains("Doe"), "título e autor: " + c.title + " / " + c.author);
        BookStorage st = BookStorage.get(h.getLevel().getServer());
        check(h, !c.cover.isEmpty() && st.hasImage(c.cover), "capa verdadeira guardada");
        int one = pageWith(c, "First page"), two = pageWith(c, "Second page"), three = pageWith(c, "Third page");
        check(h, one >= 0 && two == one + 1 && three == two + 1, "páginas separadas: " + one + " " + two + " " + three);
        check(h, c.pageName(two).equals("2"), "número da página do livro: " + c.pageName(two));
        BookBlock img = null;
        for (BookBlock b : c.pages.get(one).blocks) if (b.kind == BookBlock.Kind.IMAGE) img = b;
        check(h, img != null && st.hasImage(img.image) && Math.abs(img.aspect - 0.5f) < 0.02f, "imagem na página certa, com a proporção dela");
        check(h, !textOf(c.pages.get(0)).contains("Project Gutenberg eBook") && pageWith(c, "END OF THE PROJECT") < 0, "sem o cabeçalho do site");
        BookBlock par = c.pages.get(one).blocks.stream().filter(b -> b.text.contains("bold")).findFirst().orElseThrow();
        check(h, (par.styleAt(par.text.indexOf("bold")) & BookBlock.BOLD) != 0 && (par.styleAt(par.text.indexOf("italic")) & BookBlock.ITALIC) != 0, "negrito e itálico");
        Book.Content part = sample(h, 2);
        check(h, pageWith(part, "Second page") >= 0 && pageWith(part, "Third page") < 0 && !part.key.equals(c.key), "importa só até a página 2");
        h.succeed();
    }

    private static CompoundTag op(String op, int i) {
        CompoundTag t = new CompoundTag();
        t.putString("op", op);
        t.putInt("i", i);
        return t;
    }

    @GameTest(template = EMPTY)
    public static void readingMarkBookmarkAndTear(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "LeitorTeste");
        BookStorage st = BookStorage.get(h.getLevel().getServer());
        Book.Content c = sample(h, 0);
        st.putContent(c);
        ItemStack book = BookService.bound(st, c);
        p.getInventory().setItem(0, book);
        Book.Copy copy = st.copy(RealBookItem.copyId(book));
        check(h, copy != null && RealBookItem.pages(book) == c.pages.size() && RealBookItem.cover(book).equals(c.cover), "exemplar ligado ao item");
        BookService.handle(p, op("mark", 1));
        check(h, copy.marks.isEmpty(), "sem abrir não risca");
        CompoundTag open = op("open", 0);
        open.put("ctx", BookService.slotContext(0));
        BookService.handle(p, open);
        int page = pageWith(c, "Second page"), block = 0;
        for (int i = 0; i < c.pages.get(page).blocks.size(); i++) if (c.pages.get(page).blocks.get(i).text.contains("Second")) block = i;
        CompoundTag mark = op("mark", page);
        mark.put("mark", new BookMark(BookMark.Tool.HIGHLIGHTER, block, 0, 6, BookMark.HIGHLIGHT_COLORS[1]).save());
        BookService.handle(p, mark);
        check(h, copy.marksAt(page).isEmpty(), "sem marca-texto não destaca");
        p.getInventory().setItem(1, new ItemStack(ModItems.HIGHLIGHTER.get()));
        BookService.handle(p, mark);
        check(h, copy.marksAt(page).size() == 1 && copy.marksAt(page).get(0).color() == BookMark.HIGHLIGHT_COLORS[1], "destaque gravado");
        BookService.handle(p, op("bookmark", page));
        check(h, copy.bookmarks.isEmpty(), "sem marcador não marca");
        p.getInventory().setItem(2, new ItemStack(ModItems.BOOKMARK.get(), 2));
        BookService.handle(p, op("bookmark", page));
        check(h, copy.bookmarks.contains(page) && count(p, ModItems.BOOKMARK.get()) == 1 && RealBookItem.bookmarks(p.getInventory().getItem(0)) == 1, "marcador gasto e no livro");
        BookService.handle(p, op("tear", page));
        check(h, copy.state(page) == Book.Copy.TORN && !copy.bookmarks.contains(page) && count(p, ModItems.BOOKMARK.get()) == 2, "folha arrancada devolve o marcador");
        ItemStack sheet = ItemStack.EMPTY;
        for (ItemStack s : p.getInventory().items) if (DocumentItem.isDocument(s)) sheet = s;
        Document d = DocumentStorage.get(p.server).get(DocumentItem.documentId(sheet));
        check(h, d != null && d.type() == DocumentType.BOOK_PAGE, "a folha vira um papel");
        DocumentPage got = DocumentPage.load(d.pages().get(0).save());
        check(h, got.book != null && textOf(got.book).contains("Second page") && got.bookMarks.size() == 1 && got.edge == DocumentPage.TORN, "igual ao que era, com o destaque");
        p.getInventory().setItem(5, new ItemStack(Items.SHEARS));
        int three = pageWith(c, "Third page");
        BookService.handle(p, op("tear", three));
        check(h, copy.state(three) == Book.Copy.CUT, "com tesoura, cortada");
        BookService.handle(p, op("tear", three));
        int papers = 0;
        for (ItemStack s : p.getInventory().items) if (DocumentItem.isDocument(s)) papers++;
        check(h, papers == 2, "a mesma folha não sai duas vezes: " + papers);
        Book.Copy again = Book.Copy.load(copy.save());
        check(h, again.state(page) == Book.Copy.TORN && again.state(three) == Book.Copy.CUT && again.marks.equals(copy.marks), "exemplar salvo e lido");
        check(h, BookService.bound(st, c) != null && st.copy(RealBookItem.copyId(BookService.bound(st, c))).removed.isEmpty(), "outro exemplar continua inteiro");
        h.succeed();
    }

    // ------------------------------------------------------------------ folhas e amostra nos papéis

    private static SharingManager.Actor actor(ServerPlayer p) {
        return new SharingManager.Actor(p.getUUID(), p.getName().getString(), false, false);
    }

    private static Document twoPages(ServerPlayer p, DocumentType type, int slot) {
        DocumentStorage docs = DocumentStorage.get(p.server);
        Document d = new Document(UUID.randomUUID(), type, "Papel", p.getUUID(), p.getName().getString(), 1);
        for (int i = 0; i < 2; i++) {
            DocumentPage page = DocumentPage.blank();
            page.layers.add(DocumentLayer.text("folha " + i, 10, 10, 80, false));
            d.pages().add(page);
        }
        docs.put(d);
        ItemStack s = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(s, d);
        p.getInventory().setItem(slot, s);
        return d;
    }

    @GameTest(template = EMPTY)
    public static void pagesComeOutOfAnyDocument(GameTestHelper h) {
        ServerPlayer p = player(h, "FolhaTeste");
        DocumentStorage docs = DocumentStorage.get(p.server);
        Document d = twoPages(p, DocumentType.BOOK, 0);
        DocumentService.tearPage(p, DocContext.item(0), 1, d.revision());
        check(h, d.pages().size() == 1, "a folha saiu do papel");
        Document out = null;
        for (int i = 1; i < 36; i++)
            if (DocumentItem.isDocument(p.getInventory().getItem(i))) out = docs.get(DocumentItem.documentId(p.getInventory().getItem(i)));
        check(h, out != null && out.pages().size() == 1 && out.type() == DocumentType.PRINTED_PAGE && out.pages().get(0).paper.equals("BOOK")
                && out.pages().get(0).edge == DocumentPage.TORN && out.pages().get(0).layers.get(0).text.equals("folha 1"), "folha solta igual à que saiu");
        DocumentService.tearPage(p, DocContext.item(0), 0, -1);
        check(h, d.pages().size() == 1, "a última página não sai");
        // Salvar a folha solta não perde a borda nem o papel.
        var acc = new br.com.closelook.document.DocAccess(out, true, true);
        check(h, DocumentManager.savePage(docs, acc, actor(p), 0, -1, DocumentPage.blank().save()).ok(), "folha solta pode ser escrita");
        check(h, docs.get(out.id()).pages().get(0).edge == DocumentPage.TORN && docs.get(out.id()).pages().get(0).paper.equals("BOOK"), "borda continua rasgada");
        Document locked = twoPages(p, DocumentType.PRINTED_PAGE, 0);
        locked.setEditLocked(true);
        DocumentService.tearPage(p, DocContext.item(0), 0, -1);
        check(h, locked.pages().size() == 2, "papel travado pela administração não perde folha");
        h.succeed();
    }

    private static ItemStack sampleItem(String code, SampleItem.Source src, String dna, String... liquids) {
        ItemStack s = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(s, new SampleItem.Data(code, src, java.util.Arrays.stream(liquids).map(k -> new SampleItem.Liquid(k, k)).toList(), dna));
        return s;
    }

    @GameTest(template = EMPTY)
    public static void samplesAttachToPapersAndReports(GameTestHelper h) {
        ServerPlayer p = player(h, "AmostraTeste");
        Document d = twoPages(p, DocumentType.PRINTED_PAGE, 0);
        p.getInventory().setItem(3, sampleItem("AM-ATT01", SampleItem.Source.CUP, "Ana", "minecraft:milk_bucket"));
        p.getInventory().setItem(4, new ItemStack(Items.DIRT));
        DocumentService.attachSample(p, DocContext.item(0), 4);
        check(h, d.attachments().isEmpty() && p.getInventory().getItem(4).getCount() == 1, "só amostra se prende");
        DocumentService.attachSample(p, DocContext.item(0), 3);
        check(h, d.attachments().size() == 1 && p.getInventory().getItem(3).isEmpty(), "amostra presa");
        Document back = Document.load(d.save());
        check(h, back.attachments().size() == 1 && SampleItem.read(ItemStack.of(back.attachments().get(0))).code().equals("AM-ATT01"), "amostra salva com o papel");
        DocumentView v = new DocumentView(d.id(), d.type(), "t", d.state(), "o", 1, 1, d.pages(), true, DocContext.item(0), List.of(),
                new DocumentView.Lineage("", false, "", 0, 0, "", 0, List.of(), 0), 0, DocumentView.Mode.OPEN, null, false, 0, d.attachments());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        v.write(buf);
        check(h, d.attachments().equals(DocumentView.read(buf).attachments()), "amostra vai para a tela");
        DocumentService.detachSample(p, DocContext.item(0), 0);
        check(h, d.attachments().isEmpty() && count(p, ModItems.SAMPLE.get()) == 1, "amostra solta volta");
        // O laudo do analisador já sai com a amostra presa.
        BlockPos rel = new BlockPos(1, 1, 1);
        h.setBlock(rel, ModBlocks.LAB_ANALYZER.get());
        var be = (LabAnalyzerBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        p.setItemInHand(InteractionHand.MAIN_HAND, sampleItem("AM-ATT02", SampleItem.Source.TUBE, "", "minecraft:honey_bottle"));
        be.interact(p, InteractionHand.MAIN_HAND);
        be.finish();
        Document report = DocumentStorage.get(p.server).get(DocumentItem.documentId(be.report()));
        check(h, report.attachments().size() == 1 && SampleItem.read(ItemStack.of(report.attachments().get(0))).code().equals("AM-ATT02"), "laudo com a amostra ao lado");
        check(h, LabAnalyzerBlockEntity.ANALYSIS_TICKS == 20 * 60 * 15, "leitura de 15 minutos");
        h.succeed();
    }

    // ------------------------------------------------------------------ mesa

    @GameTest(template = EMPTY)
    public static void deskToolsWorkFromTheTable(GameTestHelper h) {
        ServerPlayer p = player(h, "MesaTeste");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        PlacedCassetteEntity cup = put(h, desk(DeskItem.Kind.PENCIL_CUP), 1.5, 1.5);
        check(h, !DeskTools.hasTool(p, BookMark.Tool.PEN), "ainda sem caneta");
        for (Item i : new Item[]{ModItems.PEN.get(), ModItems.PENCIL.get(), ModItems.HIGHLIGHTER.get(), ModItems.BOOKMARK.get()}) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(i));
            cup.interact(p, InteractionHand.MAIN_HAND);
            check(h, p.getMainHandItem().isEmpty(), "guardou no porta-lápis: " + i);
        }
        check(h, DeskItem.contents(cup.stack()).size() == 4, "quatro ferramentas dentro");
        for (BookMark.Tool t : BookMark.Tool.values()) check(h, DeskTools.hasTool(p, t), "vale de perto: " + t);
        check(h, DeskTools.take(p, s -> s.is(ModItems.BOOKMARK.get())) && DeskItem.contents(cup.stack()).size() == 3, "marcador gasto do porta-lápis");
        Vec3 here = p.position();
        p.setPos(here.x + 8, here.y, here.z);
        check(h, !DeskTools.hasTool(p, BookMark.Tool.PEN), "de longe não vale");
        p.setPos(here.x, here.y, here.z);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
        check(h, !DeskItem.accepts(cup.stack(), p.getMainHandItem()), "terra não entra");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        cup.interact(p, InteractionHand.MAIN_HAND);
        check(h, !p.getMainHandItem().isEmpty() && DeskItem.contents(cup.stack()).size() == 2, "mão vazia tira uma");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STAMP.get()));
        PlacedCassetteEntity pad = put(h, desk(DeskItem.Kind.INK_PAD), 0.8, 0.8);
        pad.interact(p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().isEmpty() && DeskTools.has(p, s -> s.is(ModItems.STAMP.get())), "carimbo descansa na almofada e vale de perto");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SIGNATURE_STAMP.get()));
        pad.interact(p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().isEmpty() && DeskItem.contents(pad.stack()).size() == 2 && DeskTools.has(p, s -> s.is(ModItems.SIGNATURE_STAMP.get())),
                "o de assinatura descansa ao lado do comum");
        check(h, !DeskItem.accepts(pad.stack(), new ItemStack(ModItems.STAMP.get())), "um de cada");
        put(h, new ItemStack(ModItems.MAGNIFIER.get()), 2.2, 2.2);
        check(h, br.com.closelook.item.MagnifierItem.has(p), "lupa na mesa vale");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void cupSnapsToCoaster(GameTestHelper h) {
        ServerPlayer p = player(h, "CopoTeste");
        BlockPos rel = new BlockPos(1, 1, 1);
        h.setBlock(rel, Blocks.STONE);
        PlacedCassetteEntity coaster = put(h, desk(DeskItem.Kind.WOOD_COASTER), 1.4, 1.4);
        ItemStack mug = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.MUG).get());
        Vec3 near = h.absoluteVec(new Vec3(1.55, 2, 1.5));
        PlacedCassetteEntity.placeAt(h.getLevel(), p, mug, h.absolutePos(rel), coaster.getY(), near);
        PlacedCassetteEntity cup = null;
        for (PlacedCassetteEntity e : h.getLevel().getEntitiesOfClass(PlacedCassetteEntity.class, coaster.getBoundingBox().inflate(0.6)))
            if (e.stack().getItem() instanceof DrinkwareItem) cup = e;
        check(h, cup != null, "xícara na mesa");
        check(h, Math.abs(cup.getX() - coaster.getX()) < 1e-4 && Math.abs(cup.getZ() - coaster.getZ()) < 1e-4, "encaixou no meio do porta-copos");
        check(h, Math.abs(cup.getY() - coaster.getY() - DeskItem.COASTER_HEIGHT) < 1e-4, "em cima dele: " + (cup.getY() - coaster.getY()));
        check(h, Math.abs(cup.restingY() - cup.getY()) < 1e-4, "e continua apoiada");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void plateSettingMovesSoilsAndComesApart(GameTestHelper h) {
        ServerPlayer p = player(h, "PratoTeste");
        h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
        PlacedCassetteEntity e = put(h, new ItemStack(ModItems.TABLEWARE.get(TablewareItem.Kind.PLATE).get()), 1.5, 1.5);
        for (TablewareItem.Kind k : new TablewareItem.Kind[]{TablewareItem.Kind.NAPKIN, TablewareItem.Kind.CUTLERY}) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TABLEWARE.get(k).get()));
            TablewareActions.interact(e, p, InteractionHand.MAIN_HAND, p.getMainHandItem(), e.stack());
            check(h, p.getMainHandItem().isEmpty(), "foi para o prato: " + k);
        }
        ItemStack plate = e.stack().copy();
        check(h, TablewareItem.hasSet(plate) && !TablewareItem.setBeside(plate), "arrumado dentro do prato");
        check(h, TablewareItem.putFood(p, plate, new ItemStack(Items.BREAD)) && TablewareItem.setBeside(plate), "com comida vai para o lado");
        TablewareItem.eat(p, plate);
        ItemStack cutlery = TablewareItem.setPart(plate, TablewareItem.SET_CUTLERY), napkin = TablewareItem.setPart(plate, TablewareItem.SET_NAPKIN);
        check(h, Drink.dirty(plate) && Drink.dirty(cutlery) && Drink.dirty(napkin), "suja tudo junto");
        check(h, Washing.washable(cutlery) && !Washing.washable(napkin), "talher lava, guardanapo não");
        e.setStack(plate);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        TablewareActions.interact(e, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, e.stack());
        check(h, TablewareItem.is(p.getMainHandItem(), TablewareItem.Kind.CUTLERY), "primeiro saem os talheres");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        TablewareActions.interact(e, p, InteractionHand.MAIN_HAND, ItemStack.EMPTY, e.stack());
        check(h, TablewareItem.is(p.getMainHandItem(), TablewareItem.Kind.NAPKIN) && !TablewareItem.hasSet(e.stack()), "depois o guardanapo");
        p.getMainHandItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().isEmpty(), "guardanapo sujo é jogado fora");
        h.succeed();
    }

    // ------------------------------------------------------------------ laboratório

    private static final String[] POTIONS = {"healing", "poison", "swiftness", "strength", "regeneration", "invisibility", "night_vision", "leaping",
            "fire_resistance", "water_breathing", "slowness", "weakness"};

    @GameTest(template = EMPTY)
    public static void milkDestroysSomePotions(GameTestHelper h) {
        int[] milk = Liquids.colorCode("minecraft:milk_bucket");
        Set<Reaction.Outcome> seen = new java.util.HashSet<>();
        for (String s : POTIONS) {
            int[] code = Liquids.colorCode("minecraft:potion/minecraft:" + s);
            Reaction.Outcome o = Reaction.outcome(code, List.of(milk));
            check(h, o == Reaction.outcome(code, List.of(milk)), "sempre o mesmo resultado");
            seen.add(o);
        }
        check(h, seen.contains(Reaction.Outcome.DESTROYED) && seen.size() > 1, "o leite destrói umas e outras não: " + seen);
        check(h, Reaction.progress(100, 100) == 0 && Reaction.progress(100, 100 + Reaction.DURATION) == 1 && Reaction.progress(100, 100 + Reaction.DURATION / 2) == 0.5f,
                "reage com o tempo");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void slidesTakeLiquidsAndStack(GameTestHelper h) {
        ServerPlayer p = player(h, "LaminaTeste");
        ItemStack slide = new ItemStack(Lab.SLIDE.get());
        check(h, slide.getMaxStackSize() == 16 && !SlideItem.load(slide, new ItemStack(Items.DIRT), p), "terra não vai na lâmina");
        ItemStack potion = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), net.minecraft.world.item.alchemy.Potions.POISON);
        check(h, SlideItem.load(slide, potion, p) && potion.getCount() == 1, "gota da poção, sem gastar o frasco");
        check(h, SlideItem.sample(slide).liquids().size() == 1 && SlideItem.drops(slide).isEmpty() && slide.getMaxStackSize() == 1, "o primeiro líquido é a amostra");
        SlideItem.load(slide, new ItemStack(Items.MILK_BUCKET), p);
        check(h, SlideItem.drops(slide).size() == 1 && SlideItem.drops(slide).get(0).key().equals("minecraft:milk_bucket"), "o leite pinga por cima");
        ItemStack top = new ItemStack(Lab.SLIDE.get());
        SlideItem.load(top, sampleItem("AM-TOP01", SampleItem.Source.TUBE, "", "minecraft:honey_bottle"), p);
        check(h, SlideItem.pileUp(slide, top, 500) && SlideItem.stacked(slide).size() == 1, "lâmina em cima da outra");
        check(h, SlideItem.contacts(slide).size() == 2 && SlideItem.contacts(slide).get(1).time() == 500, "a de cima também reage, desde que encostou");
        check(h, !Washing.washable(slide), "pilha não lava inteira");
        ItemStack off = SlideItem.takeTop(slide);
        check(h, SlideItem.sample(off).code().equals("AM-TOP01") && SlideItem.stacked(slide).isEmpty(), "desempilha como estava");
        Washing.wash(p, slide, p.blockPosition());
        check(h, SlideItem.isEmpty(slide) && slide.getTag() == null, "lavada fica como nova");
        // na mesa
        PlacedCassetteEntity e = put(h, new ItemStack(Lab.SLIDE.get()), 1.5, 1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND, sampleItem("AM-MESA1", SampleItem.Source.CUP, "Ana", "minecraft:milk_bucket"));
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().isEmpty() && SlideItem.sample(e.stack()).code().equals("AM-MESA1"), "amostra posta na lâmina da mesa");
        p.setItemInHand(InteractionHand.MAIN_HAND, off);
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, SlideItem.stacked(e.stack()).size() == 1, "empilha na mesa");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void microscopeBuildsVirusAndCentrifugeFindsItsOrigin(GameTestHelper h) {
        ServerPlayer p = player(h, "CientistaTeste");
        BlockPos mic = new BlockPos(0, 1, 0), cen = new BlockPos(2, 1, 2);
        h.setBlock(mic, Lab.MICROSCOPE.get());
        h.setBlock(cen, Lab.CENTRIFUGE.get());
        var m = (MicroscopeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(mic));
        var c = (CentrifugeBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(cen));
        ItemStack slide = new ItemStack(Lab.SLIDE.get());
        SlideItem.load(slide, sampleItem("AM-VIR01", SampleItem.Source.CUP, "Suspeito", "minecraft:milk_bucket"), p);
        p.setItemInHand(InteractionHand.MAIN_HAND, slide);
        m.interact(p, InteractionHand.MAIN_HAND);
        check(h, !m.slide().isEmpty() && p.getMainHandItem().isEmpty() && m.opens(p), "lâmina no microscópio, sem espera");
        int[] code = Liquids.colorCode("minecraft:milk_bucket");
        int other = -1;
        for (int i = 0; i < Liquids.PALETTE.length; i++) if (!MicroscopeBlockEntity.palette(m.slide()).contains(i)) other = i;
        check(h, other < 0 || !m.build(p, new Virus("x", Virus.Shape.STAR, other, code[0], code[0], 8, 2, "")), "cor que não está na lâmina não vale");
        check(h, m.build(p, new Virus("Estrela §cRoxa", Virus.Shape.STAR, code[0], code[1], code[2], 99, 2, "Falso")), "vírus montado");
        Virus v = SlideItem.virus(m.slide());
        check(h, v.donor().equals("Suspeito") && v.count() == Virus.MAX_SPIKES && v.name().equals("Estrela Roxa"), "assinatura é de quem deu o DNA: " + v);
        check(h, v.visibleDna().contains("?") && !v.visibleDna().contains("Suspeito"), "só parte da assinatura aparece");
        for (int t : v.traits()) check(h, t >= 1 && t <= 99, "características em %");
        check(h, Virus.load(v.save()).equals(v), "vírus salvo e lido");
        p.setShiftKeyDown(true);
        m.interact(p, InteractionHand.MAIN_HAND);
        p.setShiftKeyDown(false);
        ItemStack out = ItemStack.EMPTY;
        for (ItemStack s : p.getInventory().items) if (s.getItem() instanceof SlideItem) out = s.copy();
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, out);
        c.interact(p, InteractionHand.MAIN_HAND);
        check(h, c.spinning(), "centrífuga girando");
        for (int i = 0; i < CentrifugeBlockEntity.SPIN_TICKS; i++) c.tick();
        check(h, !c.spinning() && c.output().size() == 3, "saem DNA, química e a lâmina: " + c.output().size());
        SampleItem.Data dna = SampleItem.read(c.output().get(0)), chem = SampleItem.read(c.output().get(1));
        check(h, dna.liquids().isEmpty() && dna.dnaName().equals("Suspeito") && chem.dnaName().isEmpty() && chem.liquids().size() == 1, "separados");
        check(h, LabReportItem.fromSample(dna, 0).dna().equals(Liquids.dna("Suspeito")), "o DNA separado leva a quem originou");
        check(h, SlideItem.virus(c.output().get(2)) != null, "o vírus continua na lâmina");
        c.interact(p, InteractionHand.MAIN_HAND);
        check(h, c.output().isEmpty() && count(p, ModItems.SAMPLE.get()) == 2, "retirou tudo");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
        c.interact(p, InteractionHand.MAIN_HAND);
        check(h, !c.spinning(), "terra não entra");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void microscopePhotoBecomesAPaper(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "FotoTeste");
        DocumentStorage docs = DocumentStorage.get(p.server);
        // maior que 64 KB, como as fotos de verdade
        BufferedImage noise = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        java.util.Random r = new java.util.Random(4);
        for (int x = 0; x < 300; x++) for (int y = 0; y < 300; y++) noise.setRGB(x, y, r.nextInt(0xFFFFFF));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(noise, "png", out);
        check(h, !br.com.closelook.lab.C2SLabOp.photo(p, "x", "0".repeat(40)) && count(p, ModItems.DOCUMENT.get()) == 0, "sem imagem não há foto");
        String hash;
        try {
            hash = docs.storeImage(br.com.closelook.document.ImageStore.prepare(out.toByteArray()), p.getUUID(), 1).hash();
        } catch (br.com.closelook.document.ImageStore.ImageException e) {
            throw new IOException(e);
        }
        check(h, br.com.closelook.lab.C2SLabOp.photo(p, "Vírus X", hash), "foto revelada");
        ItemStack s = ItemStack.EMPTY;
        for (ItemStack i : p.getInventory().items) if (DocumentItem.isDocument(i)) s = i;
        Document d = docs.get(DocumentItem.documentId(s));
        check(h, d != null && d.type() == DocumentType.PHOTO && d.title().equals("Vírus X") && DocumentManager.references(d, hash), "fotografia com a imagem do campo");
        h.succeed();
    }

    // ------------------------------------------------------------------ riscos nos papéis

    @GameTest(template = EMPTY)
    public static void toolsDrawOnPapersButNotOnPhotos(GameTestHelper h) {
        ServerPlayer p = player(h, "RiscoTeste");
        DocumentStorage docs = DocumentStorage.get(p.server);
        var actor = SharingManager.Actor.of(br.com.closelook.core.InvestigationStorage.get(p.server), p);
        var line = new br.com.closelook.document.PageStroke(br.com.closelook.book.BookMark.Tool.PEN, 0x123456, new int[]{40, 40, 9000, 60, 400, -5});
        for (DocumentType t : List.of(DocumentType.PRINTED_PAGE, DocumentType.SMALL_NOTE, DocumentType.BOOK, DocumentType.TRANSCRIPTION)) {
            Document d = DocumentManager.create(docs, 999, actor, t, "R", null).document();
            ItemStack s = new ItemStack(ModItems.DOCUMENT.get());
            DocumentItem.bind(s, d);
            p.getInventory().clearContent();
            p.getInventory().setItem(0, s);
            DocumentService.stroke(p, DocContext.item(0), 0, line);
            check(h, d.pages().get(0).strokes.isEmpty(), "sem caneta não risca");
            p.getInventory().setItem(1, new ItemStack(ModItems.PEN.get()));
            int rev = d.revision();
            DocumentService.stroke(p, DocContext.item(0), 0, line);
            var got = d.pages().get(0).strokes;
            check(h, got.size() == 1 && got.get(0).color() == br.com.closelook.book.BookMark.PEN_COLORS[0] && got.get(0).x(1) == t.pageWidth() && got.get(0).y(2) == 0, "só tintas de verdade e dentro da folha");
            check(h, d.revision() == rev, "riscar não cria revisão");
            DocumentService.stroke(p, DocContext.item(0), 7, line);
            // editar a página mantém os riscos, e eles vão e voltam do disco
            var acc = br.com.closelook.core.DocumentAccess.resolve(p, DocContext.item(0));
            check(h, DocumentManager.savePage(docs, acc, actor, 0, d.revision(), DocumentPage.blank().save()).ok() && d.pages().get(0).strokes.size() == 1, "editar não apaga os riscos");
            check(h, DocumentPage.load(d.pages().get(0).save()).strokes.get(0).size() == 3, "salvo");
            check(h, br.com.closelook.document.PageStroke.at(d.pages().get(0).strokes, 60, 10.6) == 0 && br.com.closelook.document.PageStroke.at(d.pages().get(0).strokes, 60, 90) == -1, "acha o risco");
            DocumentService.eraseStroke(p, DocContext.item(0), 0, 0);
            check(h, d.pages().get(0).strokes.isEmpty(), "apaga");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ estante

    @GameTest(template = EMPTY)
    public static void bookShelfKeepsAndGivesTheAimedBook(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "EstanteTeste");
        BookStorage st = BookStorage.get(h.getLevel().getServer());
        Book.Content c = sample(h, 0);
        st.putContent(c);
        BlockPos rel = new BlockPos(1, 1, 1), at = h.absolutePos(rel);
        check(h, ModBlocks.BOOK_SHELVES.size() == ModBlocks.WOODS.size(), "uma de cada madeira");
        for (net.minecraft.core.Direction f : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var state = ModBlocks.BOOK_SHELVES.get("oak").get().defaultBlockState().setValue(BookShelfBlock.FACING, f);
            h.setBlock(rel, Blocks.AIR);
            h.setBlock(rel, state);
            BookShelfBlockEntity shelf = (BookShelfBlockEntity) h.getLevel().getBlockEntity(at);
            // mirar no meio da caixa de cada lugar acha o próprio lugar, nos quatro lados
            for (int i = 0; i < BookShelfBlock.SLOTS; i++) check(h, BookShelfBlock.slotAt(state, at, aim(at, f, i)) == i, "mira " + f + " " + i);
            check(h, BookShelfBlock.slotAt(state, at, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), f.getOpposite(), at, false)) == -1, "de trás não");
            ItemStack book = BookService.bound(st, c);
            UUID id = RealBookItem.copyId(book);
            use(state, h, at, p, book, aim(at, f, 9));
            check(h, p.getMainHandItem().isEmpty() && id.equals(RealBookItem.copyId(shelf.book(9))), "guardado no lugar mirado");
            use(state, h, at, p, BookService.bound(st, c), aim(at, f, 9));
            check(h, !shelf.book(8).isEmpty() || !shelf.book(10).isEmpty(), "lugar ocupado: vai para o vizinho");
            var again = new BookShelfBlockEntity(at, state);
            again.load(shelf.saveWithoutMetadata());
            check(h, id.equals(RealBookItem.copyId(again.book(9))), "salvo com a estante");
            use(state, h, at, p, ItemStack.EMPTY, aim(at, f, 9));
            check(h, id.equals(RealBookItem.copyId(p.getMainHandItem())) && shelf.book(9).isEmpty(), "pega o da mira");
            p.getInventory().clearContent();
            check(h, state.use(h.getLevel(), p, InteractionHand.MAIN_HAND, aim(at, f, 0)) == net.minecraft.world.InteractionResult.PASS, "lugar vazio, mão vazia: nada");
            check(h, new BookShelfBlockEntity(at, state).take(3).isEmpty(), "nada para tirar");
            shelf.take(8);
            shelf.take(10);
        }
        BookShelfBlockEntity shelf = (BookShelfBlockEntity) h.getLevel().getBlockEntity(at);
        for (int i = 0; i < BookShelfBlock.SLOTS; i++) check(h, shelf.put(0, BookService.bound(st, c)), "cabe o livro " + i);
        check(h, !shelf.put(0, BookService.bound(st, c)), "cheia");
        // todos se encostam, ninguém atravessa a parede nem o vizinho, e cada um continua fácil de mirar
        for (long seed = 0; seed < 300; seed++) {
            long sd = seed;
            java.util.function.IntFunction<ItemStack> some = i -> (sd * 2654435761L >> i & 1) != 0 ? shelf.book(i) : ItemStack.EMPTY;
            var places = br.com.closelook.block.ShelfLayout.of(some, seed);
            for (int i = 0; i < places.length; i++) {
                check(h, (places[i] == null) == some.apply(i).isEmpty(), "um lugar por livro");
                if (places[i] == null) continue;
                double a = Math.toRadians(places[i].angle()), half = places[i].thickness() / 2 * Math.cos(a) + places[i].height() / 2 * Math.sin(a);
                check(h, places[i].x() - half > -0.01 && places[i].x() + half < 14.01, "dentro da prateleira");
                check(h, places[i].y() + places[i].height() / 2 * Math.cos(a) + places[i].thickness() / 2 * Math.sin(a) < BookShelfBlock.ROW_HEIGHT, "cabe na altura");
                if (i % 7 < 6 && places[i + 1] != null) {
                    double gap = places[i + 1].x() - places[i].x();
                    check(h, gap > 1, "na ordem: " + gap);
                    if (places[i].angle() == 0 && places[i + 1].angle() == 0)
                        check(h, Math.abs(gap - (places[i].thickness() + places[i + 1].thickness()) / 2) < 0.01, "encostados");
                }
            }
        }
        shelf.take(5);
        for (Item it : List.of(Items.BOOK, Items.WRITTEN_BOOK, Items.ENCHANTED_BOOK, Items.KNOWLEDGE_BOOK)) {
            use(shelf.getBlockState(), h, at, p, new ItemStack(it, 1), aim(at, shelf.getBlockState().getValue(BookShelfBlock.FACING), 5));
            check(h, shelf.book(5).is(it) && p.getMainHandItem().isEmpty(), "aceita " + it);
            shelf.take(5);
        }
        check(h, !br.com.closelook.world.ShelfBooks.accepts(new ItemStack(Items.BOOKSHELF)) && !br.com.closelook.world.ShelfBooks.accepts(new ItemStack(Items.PAPER)), "só livros");
        check(h, shelf.put(5, BookService.bound(st, c)), "enche de novo");
        h.setBlock(rel, Blocks.AIR);
        h.assertItemEntityCountIs(ModItems.REAL_BOOK.get(), rel, 3, BookShelfBlock.SLOTS);
        h.succeed();
    }

    private static net.minecraft.world.phys.BlockHitResult aim(BlockPos at, net.minecraft.core.Direction f, int slot) {
        Vec3 v = BookShelfBlock.slotBox(f, slot, 1.5f, 4, 0).getCenter().add(at.getX(), at.getY(), at.getZ());
        return new net.minecraft.world.phys.BlockHitResult(v, f, at, false);
    }

    private static void use(net.minecraft.world.level.block.state.BlockState s, GameTestHelper h, BlockPos at, ServerPlayer p, ItemStack held,
                            net.minecraft.world.phys.BlockHitResult hit) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        s.use(h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
    }

    // ------------------------------------------------------------------ limite, autoria, cópias e catálogo

    private static Book.Content upload(BookStorage st, int id, ServerPlayer by, String display) {
        try {
            GutenbergParser.Parsed b = GutenbergParser.parse(Gutenberg.html(FAKE, 99));
            Book.Content c = BookService.build(st, FAKE, id, b, b.pages.size(), (a, n) -> {
            });
            c.uploader = by.getUUID();
            c.uploaderName = display;
            c.uploaderAccount = by.getGameProfile().getName();
            c.uploadedAt = 1000L + id;
            st.putContent(c);
            return c;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = EMPTY, batch = "bookdisk")
    public static void uploadsAreCountedAndCataloged(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "EnviaLivros");
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("closelook-books");
        BookStorage st = new BookStorage(dir);
        int limit = BookService.limit();
        for (int i = 0; i < limit; i++) {
            check(h, !BookService.overLimit(st, p.getUUID(), false), "ainda pode enviar: " + i);
            upload(st, 101 + i, p, "Dona Livros");
        }
        check(h, st.uploadedBy(p.getUUID()) == limit && BookService.overLimit(st, p.getUUID(), false), "chegou ao limite");
        check(h, !BookService.overLimit(st, p.getUUID(), true), "administrador não tem limite");
        check(h, !BookService.overLimit(st, UUID.randomUUID(), false) || limit == 0, "o limite é de cada um");
        upload(st, 101, p, "Dona Livros");
        check(h, st.uploadedBy(p.getUUID()) == limit, "o mesmo livro não conta duas vezes");
        // índice perdido ou estragado é refeito pelos arquivos
        java.nio.file.Files.write(dir.resolve("index.dat"), new byte[]{1, 2, 3});
        BookStorage again = new BookStorage(dir);
        check(h, again.catalog().size() == limit && again.uploadedBy(p.getUUID()) == limit, "índice refeito");
        BookStorage.Info info = again.info("pg101-all");
        check(h, info != null && info.uploaderName().equals("Dona Livros") && info.uploaderAccount().equals("EnviaLivros") && info.images().size() == 2, "autoria guardada");
        // apagar: as imagens ficam enquanto outro livro as usa
        Book.Copy copy = again.newCopy(again.content("pg101-all"));
        again.flush();
        String image = info.cover();
        for (int i = 0; i < limit; i++) {
            check(h, again.hasImage(image), "imagem ainda em uso");
            again.delete("pg" + (101 + i) + "-all", Set.of()).run();
        }
        check(h, again.catalog().isEmpty() && !again.hasImage(image) && again.content("pg101-all") == null && again.copy(copy.id) == null, "tudo apagado");
        Book.Content c = upload(again, 101, p, "Dona Livros");
        again.delete(c.key, Set.of(c.cover)).run();
        check(h, again.hasImage(c.cover), "imagem presa numa folha arrancada fica");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "bookdisk")
    public static void memoryKeepsOnlyBooksInUse(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "MemoriaTeste");
        BookStorage st = new BookStorage(java.nio.file.Files.createTempDirectory("closelook-mem"));
        Book.Content c = upload(st, 101, p, "x");
        java.util.List<UUID> ids = new java.util.ArrayList<>();
        // muito mais exemplares que o limite da memória, todos com mudança por gravar
        for (int i = 0; i < 600; i++) {
            Book.Copy k = st.newCopy(c);
            k.bookmarks.add(i % c.pages.size());
            st.changed(k);
            ids.add(k.id);
        }
        st.flush();
        st.newCopy(c);
        for (int i = 0; i < ids.size(); i++) {
            Book.Copy k = st.copy(ids.get(i));
            check(h, k != null && k.bookmarks.contains(i % c.pages.size()), "exemplar " + i + " não se perdeu");
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void craftedCopyIsItsOwnBook(GameTestHelper h) throws IOException {
        ServerPlayer p = player(h, "CopiaLivro");
        BookStorage st = BookStorage.get(h.getLevel().getServer());
        Book.Content c = sample(h, 0);
        st.putContent(c);
        ItemStack book = BookService.bound(st, c);
        Book.Copy copy = st.copy(RealBookItem.copyId(book));
        copy.marks.computeIfAbsent(1, k -> new java.util.ArrayList<>()).add(new BookMark(BookMark.Tool.HIGHLIGHTER, 0, 0, 4, BookMark.HIGHLIGHT_COLORS[0]));
        copy.removed.put(0, Book.Copy.TORN);
        copy.bookmarks.add(1);
        st.changed(copy);
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(new net.minecraft.world.inventory.AbstractContainerMenu(null, 0) {
            @Override
            public ItemStack quickMoveStack(Player q, int i) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player q) {
                return true;
            }
        }, 2, 2);
        grid.setItem(0, book);
        grid.setItem(1, new ItemStack(ModItems.REAL_BOOK.get()));
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, h.getLevel()).orElse(null);
        check(h, recipe instanceof br.com.closelook.book.BookCopyRecipe, "receita de cópia encontrada");
        ItemStack out = recipe.assemble(grid, h.getLevel().registryAccess());
        check(h, !RealBookItem.isBlank(out) && RealBookItem.copyId(out) == null && RealBookItem.cover(out).equals(c.cover), "cópia com a mesma capa");
        check(h, ItemStack.isSameItemSameTags(recipe.getRemainingItems(grid).get(0), book), "o original fica");
        RealBookItem.settle(out, h.getLevel());
        UUID id = RealBookItem.copyId(out);
        Book.Copy made = st.copy(id);
        check(h, id != null && !id.equals(copy.id) && made != null && made.content.equals(c.key), "exemplar próprio");
        check(h, made.marksAt(1).size() == 1 && made.state(0) == Book.Copy.TORN && made.bookmarks.isEmpty(), "riscos e folhas iguais, sem os marcadores");
        made.marks.remove(1);
        check(h, copy.marksAt(1).size() == 1, "mexer na cópia não mexe no original");
        // copiar a cópia também vale; dois em branco, não
        grid.setItem(0, out);
        check(h, recipe.matches(grid, h.getLevel()), "a cópia também se copia");
        grid.setItem(0, new ItemStack(ModItems.REAL_BOOK.get()));
        check(h, !((br.com.closelook.book.BookCopyRecipe) recipe).matches(grid, h.getLevel()), "dois livros em branco não fazem nada");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "bookadmin")
    public static void adminSeesAndDeletesUploads(GameTestHelper h) {
        ServerPlayer common = player(h, "ComumLivros"), admin = player(h, "AdminLivros");
        BookStorage st = BookStorage.get(h.getLevel().getServer());
        Book.Content c = upload(st, 777, common, "Nome Bonito");
        var tab = br.com.closelook.core.AdminService.Tab.BOOKS;
        var cfg = br.com.closelook.config.CloseLookConfig.SERVER;
        var before = new java.util.ArrayList<>(cfg.adminPlayers.get());
        int limit = cfg.booksPerPlayer.get();
        boolean allow = cfg.allowBookImport.get();
        try {
            br.com.closelook.core.AdminService.handle(common, tab, "delete", c.key, "", "");
            check(h, st.info(c.key) != null, "jogador comum não apaga");
            var list = new java.util.ArrayList<String>(before);
            list.add(admin.getUUID().toString());
            cfg.adminPlayers.set(list);
            String shown = br.com.closelook.core.AdminService.build(admin, tab, "nome bonito", c.key).toString();
            check(h, shown.contains("Nome Bonito") && shown.contains("ComumLivros") && shown.contains(c.key), "catálogo mostra nome e conta: " + shown);
            br.com.closelook.core.AdminService.handle(admin, tab, "limit", "", "abc", "");
            check(h, cfg.booksPerPlayer.get() == limit, "limite inválido é recusado");
            br.com.closelook.core.AdminService.handle(admin, tab, "limit", "", "9", "");
            check(h, cfg.booksPerPlayer.get() == 9 && BookService.limit() == 9, "limite mudado");
            br.com.closelook.core.AdminService.handle(admin, tab, "allow", "", "", "");
            check(h, cfg.allowBookImport.get() != allow, "envio ligado/desligado");
            br.com.closelook.core.AdminService.handle(admin, tab, "give", c.key, "", "");
            ItemStack got = admin.getInventory().items.stream().filter(s -> s.getItem() instanceof RealBookItem).findFirst().orElse(ItemStack.EMPTY);
            check(h, RealBookItem.copyId(got) != null, "exemplar entregue");
            br.com.closelook.core.AdminService.handle(admin, tab, "delete", c.key, "", "");
            check(h, st.info(c.key) == null && st.content(c.key) == null && st.copy(RealBookItem.copyId(got)) == null, "livro excluído");
        } finally {
            cfg.adminPlayers.set(before);
            cfg.booksPerPlayer.set(limit);
            cfg.booksPerPlayer.save();
            cfg.allowBookImport.set(allow);
            cfg.allowBookImport.save();
        }
        h.succeed();
    }

    private static ItemStack potion(net.minecraft.world.item.alchemy.Potion p) {
        return net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION), p);
    }

    private static void reads(GameTestHelper h, ItemStack s, StripTest.Kind... want) {
        var found = StripTest.substances(s);
        check(h, found != null && StripTest.read(found).equals(want.length == 0 ? java.util.EnumSet.noneOf(StripTest.Kind.class)
                : java.util.EnumSet.copyOf(List.of(want))), s + " deu " + (found == null ? null : StripTest.read(found)));
    }

    @GameTest(template = EMPTY)
    public static void stripsReadWhatIsThere(GameTestHelper h) {
        var P = StripTest.Kind.POISON;
        var A = StripTest.Kind.ALCOHOL;
        var M = StripTest.Kind.MEDICINE;
        reads(h, potion(net.minecraft.world.item.alchemy.Potions.POISON), P);
        reads(h, potion(net.minecraft.world.item.alchemy.Potions.HARMING), P);
        reads(h, potion(net.minecraft.world.item.alchemy.Potions.HEALING), M);
        reads(h, potion(net.minecraft.world.item.alchemy.Potions.WATER));
        reads(h, potion(net.minecraft.world.item.alchemy.Potions.SWIFTNESS));
        reads(h, new ItemStack(Items.MILK_BUCKET), M);
        reads(h, new ItemStack(Items.SPIDER_EYE), P);
        reads(h, new ItemStack(Items.BREAD));
        ItemStack stew = new ItemStack(Items.SUSPICIOUS_STEW);
        net.minecraft.world.item.SuspiciousStewItem.saveMobEffect(stew, net.minecraft.world.effect.MobEffects.POISON, 100);
        reads(h, stew, P);
        for (var l : ModItems.LIQUOR.values()) reads(h, new ItemStack(l.get()), A);
        check(h, StripTest.substances(new ItemStack(Items.DIRT)) == null, "terra não se testa");
        // vinho temperado com veneno: cheio, e depois só com o resto seco
        ServerPlayer p = player(h, "TiraLeitura");
        ItemStack cup = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.WINE).get());
        check(h, StripTest.substances(cup).isEmpty(), "taça limpa");
        Drink.fill(cup, new ItemStack(ModItems.LIQUOR.get(br.com.closelook.item.LiquorItem.Liquor.RED_WINE).get()));
        reads(h, cup, A);
        Drink.season(cup, potion(net.minecraft.world.item.alchemy.Potions.POISON), "Ana");
        reads(h, cup, P, A);
        ItemStack sample = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(sample, br.com.closelook.core.LabService.sampleOf(cup, p.getRandom()));
        reads(h, sample, P, A);
        Drink.markDrunk(cup, p);
        reads(h, cup, P, A);
        Drink.wash(cup);
        check(h, StripTest.substances(cup).isEmpty(), "lavada não acusa nada");
        ItemStack mug = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.MUG).get());
        Drink.fillCoffee(mug);
        reads(h, mug);
        ItemStack plate = new ItemStack(ModItems.TABLEWARE.get(TablewareItem.Kind.PLATE).get());
        TablewareItem.putFood(p, plate, new ItemStack(Items.PUFFERFISH));
        reads(h, plate, P);
        ItemStack slide = new ItemStack(Lab.SLIDE.get());
        SlideItem.load(slide, potion(net.minecraft.world.item.alchemy.Potions.REGENERATION), p);
        reads(h, slide, M);
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stripIsSpentAndKeptAsEvidence(GameTestHelper h) {
        ServerPlayer p = player(h, "TiraUso");
        p.getAbilities().instabuild = false;
        p.getInventory().selected = 0;
        ItemStack cup = new ItemStack(ModItems.DRINKWARE.get(DrinkwareItem.Kind.GLASS).get());
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Lab.TEST_STRIP.get(), 2));
        p.setItemInHand(InteractionHand.OFF_HAND, cup);
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().getCount() == 2, "copo limpo não gasta tira");
        Drink.fill(cup, potion(net.minecraft.world.item.alchemy.Potions.POISON));
        CompoundTag before = cup.getTag().copy();
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
        check(h, p.getMainHandItem().getCount() == 1 && !TestStripItem.used(p.getMainHandItem()) && count(p, Lab.TEST_STRIP.get()) == 2, "gasta uma e devolve usada");
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
        check(h, count(p, Lab.TEST_STRIP.get()) == 2 && TestStripItem.used(p.getMainHandItem()), "a última tira da pilha não some");
        check(h, before.equals(cup.getTag()), "a bebida continua intacta");
        ItemStack used = p.getMainHandItem();
        check(h, TestStripItem.result(used).equals(java.util.EnumSet.of(StripTest.Kind.POISON)) && used.getMaxStackSize() == 1, "leitura na tira");
        check(h, TestStripItem.padColor(used, 0) == StripTest.Kind.POISON.color && TestStripItem.padColor(used, 1) != StripTest.Kind.ALCOHOL.color, "cores");
        check(h, !TestStripItem.dip(p, used, new ItemStack(Items.MILK_BUCKET)), "tira usada não reage de novo");
        check(h, Lab.attachable(used) && !Lab.attachable(new ItemStack(Lab.TEST_STRIP.get())), "só a usada vai no laudo");
        // na mesa: testa o copo sem pegar, e a tira usada pode ficar ali
        PlacedCassetteEntity e = put(h, cup.copy(), 1.5, 1.5);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Lab.TEST_STRIP.get()));
        e.interact(p, InteractionHand.MAIN_HAND);
        check(h, !e.isRemoved() && Drink.filled(e.stack()) && TestStripItem.used(p.getMainHandItem()), "testa na mesa");
        check(h, PlacedCassetteEntity.placeable(used), "fica na mesa");
        // o coletor tinha o mesmo risco na última unidade
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.SAMPLE_COLLECTOR.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, cup);
        p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
        check(h, count(p, ModItems.SAMPLE.get()) == 1 && count(p, ModItems.SAMPLE_COLLECTOR.get()) == 0, "o último coletor entrega a amostra");
        h.succeed();
    }
}
