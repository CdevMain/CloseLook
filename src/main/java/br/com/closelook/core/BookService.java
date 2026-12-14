package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.book.Book;
import br.com.closelook.book.BookBlock;
import br.com.closelook.book.BookMark;
import br.com.closelook.book.BookPage;
import br.com.closelook.book.BookStorage;
import br.com.closelook.book.Gutenberg;
import br.com.closelook.book.GutenbergParser;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.document.DocResult;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.packets.S2CBook;
import br.com.closelook.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Livros importados, lado servidor: baixa o livro do link (fora da thread do jogo), entrega as páginas a quem está lendo
 * e aplica o que o leitor faz no exemplar — marcar página, riscar, arrancar ou cortar folha.
 */
public final class BookService {
    private static final int COVER_SIDE = 640, IMAGE_SIDE = 768, IMAGE_BYTES = 420 * 1024, MAX_IMAGES = 2000;
    private static final double REACH = 8;

    /** Livro lido do link, esperando o jogador escolher até que página importar. */
    private record Draft(int bookId, GutenbergParser.Parsed parsed) {
    }

    private static final Map<UUID, Draft> DRAFTS = new ConcurrentHashMap<>();
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Viewing> VIEWERS = new ConcurrentHashMap<>();
    private static ExecutorService worker;

    private record Viewing(UUID copy, CompoundTag context) {
    }

    private BookService() {
    }

    private static synchronized ExecutorService worker() {
        if (worker == null) worker = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "Close Look - livros");
            t.setDaemon(true);
            return t;
        });
        return worker;
    }

    public static void untrack(UUID player) {
        VIEWERS.remove(player);
        DRAFTS.remove(player);
    }

    public static synchronized void clear() {
        VIEWERS.clear();
        DRAFTS.clear();
        BUSY.clear();
        if (worker != null) worker.shutdownNow();
        worker = null;
        BookStorage.clear();
    }

    private static CompoundTag msg(String kind) {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind);
        return t;
    }

    private static void send(ServerPlayer p, CompoundTag t) {
        NetworkHandler.sendTo(p, new S2CBook(t));
    }

    private static void fail(ServerPlayer p, String key) {
        CompoundTag t = msg("fail");
        t.putString("error", key);
        send(p, t);
    }

    private static boolean locked(ServerPlayer p) {
        return SharingManager.Actor.of(InvestigationStorage.get(p.server), p).editLocked();
    }

    private static boolean admin(ServerPlayer p) {
        return br.com.closelook.admin.AdminPermissions.isAdmin(p);
    }

    /** Quantos livros um jogador comum pode enviar; administradores não têm limite. */
    public static int limit() {
        return CloseLookConfig.SERVER.booksPerPlayer.get();
    }

    /** Se este envio de livro novo passa do limite do jogador. */
    public static boolean overLimit(BookStorage storage, UUID player, boolean admin) {
        return !admin && storage.uploadedBy(player) >= limit();
    }

    public static boolean importing() {
        return !BUSY.isEmpty();
    }

    /** Apaga um livro do catálogo e fecha a leitura de quem está com ele aberto. Falso se há importação em andamento. */
    public static boolean delete(MinecraftServer server, String key) throws IOException {
        if (importing()) return false;
        BookStorage storage = BookStorage.get(server);
        for (Map.Entry<UUID, Viewing> e : new ArrayList<>(VIEWERS.entrySet())) {
            Book.Copy c = storage.copy(e.getValue().copy());
            if (c == null || !c.content.equals(key)) continue;
            VIEWERS.remove(e.getKey());
            ServerPlayer o = server.getPlayerList().getPlayer(e.getKey());
            if (o != null) send(o, msg("gone"));
        }
        // imagens em folhas já arrancadas continuam existindo
        Set<String> keep = new java.util.HashSet<>();
        DocumentStorage docs = DocumentStorage.get(server);
        for (var e : new ArrayList<>(docs.entries())) {
            if (e.type() != br.com.closelook.document.DocumentType.BOOK_PAGE) continue;
            Document d = docs.get(e.id());
            if (d == null) continue;
            for (var page : d.pages()) if (page.book != null) for (BookBlock b : page.book.blocks) if (b.image != null) keep.add(b.image);
        }
        worker().execute(storage.delete(key, keep));
        return true;
    }

    // ------------------------------------------------------------------ pedidos do cliente

    public static void handle(ServerPlayer p, CompoundTag a) {
        switch (a.getString("op")) {
            case "inspect" -> inspect(p, a.getString("link"));
            case "import" -> startImport(p, a.getString("upto"));
            case "open" -> open(p, a.getCompound("ctx"));
            case "close" -> VIEWERS.remove(p.getUUID());
            case "page" -> page(p, a.getInt("i"));
            case "bookmark" -> bookmark(p, a.getInt("i"));
            case "mark" -> mark(p, a.getInt("i"), BookMark.load(a.getCompound("mark")));
            case "erase" -> erase(p, a.getInt("i"), a.getInt("n"));
            case "tear" -> tear(p, a.getInt("i"));
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ importação

    private static void inspect(ServerPlayer p, String link) {
        if (!CloseLookConfig.SERVER.allowBookImport.get() && !admin(p) || locked(p)) {
            fail(p, "closelook.book.error.disabled");
            return;
        }
        int id = Gutenberg.bookId(link);
        if (id <= 0) {
            fail(p, "closelook.book.error.link");
            return;
        }
        if (!BUSY.add(p.getUUID())) {
            fail(p, "closelook.book.error.busy");
            return;
        }
        MinecraftServer server = p.server;
        BookStorage storage = BookStorage.get(server);
        UUID who = p.getUUID();
        int used = storage.uploadedBy(who), limit = admin(p) ? -1 : limit();
        worker().execute(() -> {
            CompoundTag t;
            try {
                GutenbergParser.Parsed b = GutenbergParser.parse(Gutenberg.html(Gutenberg.WEB, id));
                if (b.pages.isEmpty()) throw new IOException("livro sem páginas");
                DRAFTS.put(who, new Draft(id, b));
                t = msg("info");
                t.putInt("used", used);
                t.putInt("limit", limit);
                t.putString("title", b.title);
                t.putString("author", b.author);
                t.putString("language", b.language);
                t.putInt("pages", b.pages.size());
                t.putString("last", b.lastLabel());
                t.putBoolean("numbered", b.numbered);
                t.putInt("images", b.images(b.pages.size()).size());
                try {
                    t.putString("cover", cover(storage, Gutenberg.WEB, id, b).hash());
                } catch (IOException e) {
                    CloseLook.LOGGER.info("Close Look: livro {} sem capa ({})", id, e.getMessage());
                }
            } catch (IOException | RuntimeException e) {
                CloseLook.LOGGER.warn("Close Look: não foi possível ler o livro {} do Project Gutenberg", id, e);
                t = msg("fail");
                t.putString("error", "closelook.book.error.download");
            } finally {
                BUSY.remove(who);
            }
            reply(server, who, t);
        });
    }

    private static void reply(MinecraftServer server, UUID who, CompoundTag t) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(who);
            if (p != null) send(p, t);
            else DRAFTS.remove(who); // saiu antes da resposta: não guarda o livro inteiro à toa
        });
    }

    /** A capa do livro; sem uma no texto, a miniatura que o site gera. */
    private static Gutenberg.Picture cover(BookStorage storage, Gutenberg.Source web, int id, GutenbergParser.Parsed b) throws IOException {
        IOException last = new IOException("sem capa");
        for (String src : new String[]{b.cover, "pg" + id + ".cover.medium.jpg"}) {
            String url = src.isEmpty() ? null : Gutenberg.imageUrl(id, src);
            if (url == null) continue;
            try {
                Gutenberg.Picture pic = Gutenberg.picture(web.get(url, Gutenberg.MAX_IMAGE), COVER_SIDE, IMAGE_BYTES * 2);
                storage.putImage(pic.hash(), pic.png());
                return pic;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    private static void startImport(ServerPlayer p, String upto) {
        Draft d = DRAFTS.get(p.getUUID());
        if (d == null) {
            fail(p, "closelook.book.error.expired");
            return;
        }
        if (locked(p) || !CloseLookConfig.SERVER.allowBookImport.get() && !admin(p)) {
            fail(p, "closelook.book.error.disabled");
            return;
        }
        int count = upto.isBlank() ? d.parsed().pages.size() : d.parsed().countUpTo(upto);
        if (count <= 0) {
            fail(p, "closelook.book.error.page");
            return;
        }
        if (blank(p).isEmpty()) {
            fail(p, "closelook.book.error.no_blank");
            return;
        }
        if (!BUSY.add(p.getUUID())) {
            fail(p, "closelook.book.error.busy");
            return;
        }
        MinecraftServer server = p.server;
        BookStorage storage = BookStorage.get(server);
        UUID who = p.getUUID();
        // livro que o servidor já tem: só entrega um exemplar, sem baixar de novo e sem contar no limite
        Book.Content ready = storage.content(key(d.bookId(), count, d.parsed().pages.size()));
        if (ready != null && ready.missing == 0) {
            BUSY.remove(who);
            deliver(p, storage, ready);
            return;
        }
        boolean fresh = ready == null;
        if (fresh && overLimit(storage, who, admin(p))) {
            BUSY.remove(who);
            fail(p, "closelook.book.error.limit");
            return;
        }
        String name = p.getDisplayName().getString(), account = p.getGameProfile().getName();
        worker().execute(() -> {
            try {
                Book.Content c = build(storage, Gutenberg.WEB, d.bookId(), d.parsed(), count, (done, total) -> {
                    CompoundTag t = msg("progress");
                    t.putInt("done", done);
                    t.putInt("total", total);
                    reply(server, who, t);
                });
                c.uploader = fresh ? who : ready.uploader;
                c.uploaderName = fresh ? name : ready.uploaderName;
                c.uploaderAccount = fresh ? account : ready.uploaderAccount;
                c.uploadedAt = fresh ? System.currentTimeMillis() : ready.uploadedAt;
                storage.writeContent(c);
                server.execute(() -> finishImport(server, who, c));
            } catch (IOException | RuntimeException e) {
                CloseLook.LOGGER.warn("Close Look: importação do livro {} falhou", d.bookId(), e);
                CompoundTag t = msg("fail");
                t.putString("error", "closelook.book.error.download");
                reply(server, who, t);
            } finally {
                BUSY.remove(who);
            }
        });
    }

    private static String key(int id, int count, int all) {
        return "pg" + id + "-" + (count >= all ? "all" : "n" + count);
    }

    public interface Progress {
        void at(int done, int total);
    }

    /** Monta a edição: baixa as imagens das páginas pedidas, põe no lugar e divide em folhas. Roda fora da thread do jogo. */
    public static Book.Content build(BookStorage storage, Gutenberg.Source web, int id, GutenbergParser.Parsed b, int count, Progress progress)
            throws IOException {
        Book.Content c = new Book.Content();
        c.key = key(id, count, b.pages.size());
        c.title = b.title;
        c.author = b.author;
        c.language = b.language;
        c.link = Gutenberg.pageUrl(id);
        try {
            Gutenberg.Picture pic = cover(storage, web, id, b);
            c.cover = pic.hash();
            c.coverWidth = pic.width();
            c.coverHeight = pic.height();
            c.coverColor = pic.color();
        } catch (IOException e) {
            CloseLook.LOGGER.info("Close Look: livro {} sem capa ({})", id, e.getMessage());
        }
        List<String> wanted = new ArrayList<>(b.images(count));
        if (wanted.size() > MAX_IMAGES) wanted = wanted.subList(0, MAX_IMAGES);
        Map<String, Gutenberg.Picture> ready = new HashMap<>();
        int done = 0;
        progress.at(0, wanted.size());
        for (String src : wanted) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("servidor encerrando");
            String url = Gutenberg.imageUrl(id, src);
            for (int attempt = 0; url != null && attempt < 3; attempt++) {
                try {
                    Gutenberg.Picture pic = Gutenberg.picture(web.get(url, Gutenberg.MAX_IMAGE), IMAGE_SIDE, IMAGE_BYTES);
                    storage.putImage(pic.hash(), pic.png());
                    ready.put(src, new Gutenberg.Picture(pic.hash(), new byte[0], pic.width(), pic.height(), 0));
                    break;
                } catch (IOException e) {
                    if (attempt == 2) CloseLook.LOGGER.warn("Close Look: imagem {} do livro {} não baixada: {}", src, id, e.getMessage());
                }
            }
            progress.at(++done, wanted.size());
        }
        List<BookPage> pages = new ArrayList<>();
        Set<String> lost = new java.util.HashSet<>();
        for (BookPage src : b.pages.subList(0, Math.min(count, b.pages.size()))) {
            BookPage copy = BookPage.load(src.save());
            for (BookBlock block : copy.blocks) {
                if (block.kind != BookBlock.Kind.IMAGE) continue;
                Gutenberg.Picture pic = ready.get(block.image);
                if (pic == null) {
                    lost.add(block.image);
                    block.image = "";
                } else {
                    block.image = pic.hash();
                    block.aspect = pic.height() / (float) pic.width();
                }
            }
            pages.add(copy);
        }
        c.missing = lost.size();
        c.pages.addAll(GutenbergParser.sheets(pages, b.numbered));
        return c;
    }

    /** Um livro para importar (ainda em branco) com o jogador. */
    private static ItemStack blank(ServerPlayer p) {
        var inv = p.getInventory();
        ItemStack held = p.getMainHandItem();
        if (RealBookItem.isBlank(held)) return held;
        for (int i = 0; i < inv.getContainerSize(); i++) if (RealBookItem.isBlank(inv.getItem(i))) return inv.getItem(i);
        return ItemStack.EMPTY;
    }

    private static void finishImport(MinecraftServer server, UUID who, Book.Content c) {
        BookStorage storage = BookStorage.get(server);
        storage.register(c);
        ServerPlayer p = server.getPlayerList().getPlayer(who);
        if (p != null) deliver(p, storage, c);
    }

    private static void deliver(ServerPlayer p, BookStorage storage, Book.Content c) {
        DRAFTS.remove(p.getUUID());
        ItemStack blank = blank(p);
        if (blank.isEmpty()) {
            fail(p, "closelook.book.error.no_blank");
            return;
        }
        ItemStack book = bound(storage, c);
        if (blank.getCount() == 1 && p.getMainHandItem() == blank) p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, book);
        else {
            blank.shrink(1);
            if (!p.getInventory().add(book)) p.drop(book, false);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PUT, SoundSource.PLAYERS, 1f, 0.9f);
        CompoundTag t = msg("done");
        t.putString("title", c.title);
        t.putInt("pages", c.pages.size());
        t.putInt("missing", c.missing);
        send(p, t);
    }

    /** Exemplar novo da edição, como item. */
    public static ItemStack bound(BookStorage storage, Book.Content c) {
        ItemStack s = new ItemStack(ModItems.REAL_BOOK.get());
        RealBookItem.bind(s, c, storage.newCopy(c));
        return s;
    }

    // ------------------------------------------------------------------ leitura

    /** O livro no lugar indicado (slot do inventário ou mesa ao alcance), ou vazio. */
    static ItemStack stackAt(ServerPlayer p, CompoundTag ctx) {
        if (ctx.hasUUID("entity")) {
            Entity e = p.serverLevel().getEntity(ctx.getUUID("entity"));
            return e instanceof PlacedCassetteEntity pc && p.distanceToSqr(e) <= REACH * REACH ? pc.stack() : ItemStack.EMPTY;
        }
        int slot = ctx.getInt("slot");
        return slot >= 0 && slot < p.getInventory().getContainerSize() ? p.getInventory().getItem(slot) : ItemStack.EMPTY;
    }

    public static CompoundTag slotContext(int slot) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", slot);
        return t;
    }

    public static CompoundTag entityContext(UUID entity) {
        CompoundTag t = new CompoundTag();
        t.putUUID("entity", entity);
        return t;
    }

    public static void open(ServerPlayer p, CompoundTag ctx) {
        ItemStack s = stackAt(p, ctx);
        BookStorage storage = BookStorage.get(p.server);
        Book.Copy copy = storage.copy(RealBookItem.copyId(s));
        Book.Content c = copy == null ? null : storage.content(copy.content);
        if (c == null) {
            p.displayClientMessage(Component.translatable("closelook.book.error.gone"), true);
            return;
        }
        VIEWERS.put(p.getUUID(), new Viewing(copy.id, ctx.copy()));
        CompoundTag t = msg("open");
        t.putUUID("id", copy.id);
        t.put("ctx", ctx.copy());
        t.putString("title", c.title);
        t.putString("author", c.author);
        t.putString("link", c.link);
        // quem enviou: só a administração recebe
        if (admin(p) && c.uploader != null) t.putString("by", c.uploaderName + " (" + c.uploaderAccount + ")");
        t.putString("cover", c.cover);
        t.putInt("cw", c.coverWidth);
        t.putInt("ch", c.coverHeight);
        t.putInt("cc", c.coverColor);
        t.putInt("n", c.pages.size());
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < c.pages.size(); i++) names.append(i == 0 ? "" : "\n").append(c.pageName(i));
        // Uma string de NBT guarda até 64 KB; nomes de página são curtos, mas um livro enorme é dividido.
        ListTag parts = new ListTag();
        for (int i = 0; i < names.length(); i += 12000)
            parts.add(net.minecraft.nbt.StringTag.valueOf(names.substring(i, Math.min(names.length(), i + 12000))));
        t.put("names", parts);
        ListTag ch = new ListTag();
        for (Book.Chapter x : c.chapters()) {
            CompoundTag e = new CompoundTag();
            e.putString("t", x.title());
            e.putInt("p", x.page());
            ch.add(e);
        }
        t.put("chapters", ch);
        state(t, copy);
        send(p, t);
    }

    private static void state(CompoundTag t, Book.Copy copy) {
        t.putIntArray("bookmarks", copy.bookmarks.stream().mapToInt(Integer::intValue).toArray());
        t.putIntArray("removed", copy.removed.keySet().stream().mapToInt(Integer::intValue).toArray());
    }

    /** O exemplar que o jogador está lendo, conferindo de novo se ele ainda está ao alcance; nulo se não. */
    private static Book.Copy reading(ServerPlayer p) {
        Viewing v = VIEWERS.get(p.getUUID());
        if (v == null) return null;
        if (!v.copy().equals(RealBookItem.copyId(stackAt(p, v.context())))) {
            VIEWERS.remove(p.getUUID());
            send(p, msg("gone"));
            return null;
        }
        return BookStorage.get(p.server).copy(v.copy());
    }

    private static CompoundTag pageTag(Book.Content c, Book.Copy copy, int i) {
        CompoundTag t = msg("page");
        t.putInt("i", i);
        t.putByte("state", copy.state(i));
        if (copy.state(i) == Book.Copy.WHOLE) {
            t.put("page", c.pages.get(i).save());
            t.put("marks", BookMark.saveAll(copy.marksAt(i)));
        }
        state(t, copy);
        return t;
    }

    private static void page(ServerPlayer p, int i) {
        Book.Copy copy = reading(p);
        Book.Content c = copy == null ? null : BookStorage.get(p.server).content(copy.content);
        if (c != null && i >= 0 && i < c.pages.size()) send(p, pageTag(c, copy, i));
    }

    /** Manda a página mudada para todos que estão lendo este exemplar. */
    private static void broadcast(MinecraftServer server, Book.Copy copy, int i) {
        BookStorage storage = BookStorage.get(server);
        storage.changed(copy);
        Book.Content c = storage.content(copy.content);
        if (c == null) return;
        CompoundTag t = pageTag(c, copy, i);
        for (Map.Entry<UUID, Viewing> e : VIEWERS.entrySet()) {
            if (!e.getValue().copy().equals(copy.id)) continue;
            ServerPlayer o = server.getPlayerList().getPlayer(e.getKey());
            if (o != null) send(o, t);
        }
    }

    private static Book.Content editable(ServerPlayer p, Book.Copy copy, int i) {
        if (copy == null) return null;
        Book.Content c = BookStorage.get(p.server).content(copy.content);
        if (c == null || i < 0 || i >= c.pages.size() || copy.state(i) != Book.Copy.WHOLE) return null;
        if (locked(p)) {
            p.displayClientMessage(Component.translatable(BoardStatus.NO_PERMISSION.translationKey()), true);
            return null;
        }
        return c;
    }

    /** Põe um marcador de página (gasta o item) ou tira o que está ali (devolve o item). */
    private static void bookmark(ServerPlayer p, int i) {
        Book.Copy copy = reading(p);
        if (editable(p, copy, i) == null) return;
        ItemStack marker = new ItemStack(ModItems.BOOKMARK.get());
        if (copy.bookmarks.remove(i)) {
            if (!p.getAbilities().instabuild && !p.getInventory().add(marker)) p.drop(marker, false);
        } else {
            if (!DeskTools.take(p, s -> s.is(ModItems.BOOKMARK.get()))) {
                p.displayClientMessage(Component.translatable("closelook.book.no_bookmark"), true);
                return;
            }
            copy.bookmarks.add(i);
        }
        p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6f, 1.4f);
        refreshStack(p, copy);
        broadcast(p.server, copy, i);
    }

    private static void refreshStack(ServerPlayer p, Book.Copy copy) {
        Viewing v = VIEWERS.get(p.getUUID());
        if (v == null) return;
        ItemStack s = stackAt(p, v.context());
        RealBookItem.setBookmarks(s, copy.bookmarks.size());
        if (v.context().hasUUID("entity") && p.serverLevel().getEntity(v.context().getUUID("entity")) instanceof PlacedCassetteEntity pc)
            pc.setStack(s);
    }

    private static void mark(ServerPlayer p, int i, BookMark m) {
        Book.Copy copy = reading(p);
        Book.Content c = editable(p, copy, i);
        if (c == null) return;
        if (!DeskTools.hasTool(p, m.tool())) {
            p.displayClientMessage(Component.translatable("closelook.book.no_tool"), true);
            return;
        }
        BookPage page = c.pages.get(i);
        if (m.block() < 0 || m.block() >= page.blocks.size()) return;
        BookBlock b = page.blocks.get(m.block());
        int from = Math.max(0, m.start()), to = Math.min(b.text.length(), m.end());
        List<BookMark> all = new ArrayList<>(copy.marksAt(i));
        if (b.kind != BookBlock.Kind.TEXT || from >= to || all.size() >= BookMark.MAX_PER_PAGE) return;
        all.add(new BookMark(m.tool(), m.block(), from, to, BookMark.color(m.tool(), m.color())));
        copy.marks.put(i, all);
        broadcast(p.server, copy, i);
    }

    private static void erase(ServerPlayer p, int i, int n) {
        Book.Copy copy = reading(p);
        if (editable(p, copy, i) == null) return;
        List<BookMark> all = new ArrayList<>(copy.marksAt(i));
        if (n < 0 || n >= all.size()) return;
        all.remove(n);
        copy.marks.put(i, all);
        broadcast(p.server, copy, i);
    }

    private static void tear(ServerPlayer p, int i) {
        Book.Copy copy = reading(p);
        Book.Content c = editable(p, copy, i);
        if (c == null) return;
        boolean cut = DeskTools.hasScissors(p);
        SharingManager.Actor actor = SharingManager.Actor.of(InvestigationStorage.get(p.server), p);
        BookPage page = BookPage.load(c.pages.get(i).save());
        DocResult r = DocumentManager.bookPage(DocumentStorage.get(p.server), DocumentManager.maxDocuments(), actor,
                c.title + " — " + c.pageName(i), page, copy.marksAt(i), cut);
        if (!r.ok()) {
            p.displayClientMessage(Component.translatable(r.status().translationKey()), true);
            return;
        }
        boolean hadMarker = copy.bookmarks.remove(i);
        copy.removed.put(i, cut ? Book.Copy.CUT : Book.Copy.TORN);
        copy.marks.remove(i);
        give(p, r.document(), cut);
        if (hadMarker) {
            ItemStack marker = new ItemStack(ModItems.BOOKMARK.get());
            if (!p.getInventory().add(marker)) p.drop(marker, false);
        }
        refreshStack(p, copy);
        broadcast(p.server, copy, i);
    }

    /** Entrega a folha arrancada ou cortada e toca o som (a tesoura, ou o papel rasgando). */
    static void give(ServerPlayer p, Document d, boolean cut) {
        ItemStack item = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(item, d);
        if (!p.getInventory().add(item)) p.drop(item, false);
        var sounds = br.com.closelook.registry.ModSounds.PAGE_TEAR.get();
        if (cut) p.level().playSound(null, p.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 0.8f, 1.15f);
        else p.level().playSound(null, p.blockPosition(), sounds, SoundSource.PLAYERS, 0.9f, 0.95f + p.getRandom().nextFloat() * 0.1f);
        p.displayClientMessage(Component.translatable(cut ? "closelook.page.cut" : "closelook.page.torn"), true);
    }
}
