package br.com.closelook.compat;

import br.com.closelook.CloseLook;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.item.DocumentItem;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registro dos adaptadores de livros e fotografias. Adaptadores nativos vêm antes dos genéricos;
 * outros mods podem registrar os seus com {@link #registerBook}/{@link #registerPhoto} durante o
 * carregamento. A ausência de um mod nunca impede o Close Look de carregar: nenhum adaptador
 * referencia classes de outros mods diretamente.
 */
public final class CompatRegistry {
    private static final List<BookAdapter> BOOKS = new CopyOnWriteArrayList<>();
    private static final List<CameraAdapter> PHOTOS = new CopyOnWriteArrayList<>();
    private static final List<InventoryAdapter> INVENTORIES = new CopyOnWriteArrayList<>();
    private static final List<ExternalStorageAdapter> STORAGES = new CopyOnWriteArrayList<>();
    public static final String CURIOS = "curios";
    @Nullable
    private static volatile CuriosAdapter curios;
    private static volatile boolean optionalLoaded;

    static {
        BOOKS.add(new VanillaBookAdapter());
        BOOKS.add(new GenericBookAdapter());
        PHOTOS.add(new EmbeddedPngPhotoAdapter());
        PHOTOS.add(new CameraModPhotoAdapter());
        PHOTOS.add(new CameraptureModPhotoAdapter());
        INVENTORIES.add(new VanillaInventoryAdapter());
        INVENTORIES.add(new CarriedStorageInventoryAdapter());
        STORAGES.add(new VanillaStorageAdapter());
        STORAGES.add(new CapabilityStorageAdapter());
    }

    /**
     * Integrações opcionais: só são ativadas se o mod estiver carregado (verificado pelo {@code ModList} do
     * Forge). Chamado no setup comum; repetir não tem efeito.
     */
    public static synchronized void loadOptional() {
        if (optionalLoaded) return;
        optionalLoaded = true;
        net.minecraftforge.fml.ModList mods = net.minecraftforge.fml.ModList.get();
        if (mods != null && mods.isLoaded(CURIOS)) {
            CuriosAdapter c = ReflectiveCuriosAdapter.create();
            if (c != null) registerCurios(c);
        }
    }

    public static void registerCurios(CuriosAdapter adapter) {
        curios = adapter;
        registerInventory(new CuriosInventoryAdapter(adapter));
    }

    @Nullable
    public static CuriosAdapter curios() {
        return curios;
    }

    public static void registerInventory(InventoryAdapter adapter) {
        if (adapter.level() == CompatLevel.NATIVE) INVENTORIES.add(1, adapter);
        else INVENTORIES.add(adapter);
        CloseLook.LOGGER.info("Adaptador de inventário registrado: {} ({})", adapter.id(), adapter.level());
    }

    public static void registerStorage(ExternalStorageAdapter adapter) {
        if (adapter.level() == CompatLevel.NATIVE) STORAGES.add(0, adapter);
        else STORAGES.add(adapter);
        CloseLook.LOGGER.info("Adaptador de armazenamento registrado: {} ({})", adapter.id(), adapter.level());
    }

    public static List<InventoryAdapter> inventories() {
        return List.copyOf(INVENTORIES);
    }

    public static List<ExternalStorageAdapter> storages() {
        return List.copyOf(STORAGES);
    }

    public static List<BookAdapter> books() {
        return List.copyOf(BOOKS);
    }

    public static List<CameraAdapter> cameras() {
        return List.copyOf(PHOTOS);
    }

    /** Tudo o que o jogador carrega, por todos os adaptadores; um adaptador com erro é ignorado. */
    public static void forEachCarried(net.minecraft.server.level.ServerPlayer player, InventoryAdapter.StackVisitor visitor) {
        for (InventoryAdapter a : INVENTORIES) {
            try {
                a.forEach(player, visitor);
            } catch (RuntimeException e) {
                CloseLook.LOGGER.warn("Adaptador de inventário {} falhou", a.id(), e);
            }
        }
    }

    /** Adaptador do bloco que guarda itens, ou null se o bloco não for um armazenamento conhecido. */
    @Nullable
    public static ExternalStorageAdapter storage(@Nullable net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be == null) return null;
        for (ExternalStorageAdapter a : STORAGES) {
            try {
                if (a.matches(be)) return a;
            } catch (RuntimeException e) {
                CloseLook.LOGGER.warn("Adaptador de armazenamento {} falhou", a.id(), e);
            }
        }
        return null;
    }

    private CompatRegistry() {
    }

    /** Registra um adaptador de livro; nativos entram antes dos genéricos. */
    public static void registerBook(BookAdapter adapter) {
        if (adapter.level() == CompatLevel.NATIVE) BOOKS.add(0, adapter);
        else BOOKS.add(adapter);
        CloseLook.LOGGER.info("Adaptador de livro registrado: {} ({})", adapter.id(), adapter.level());
    }

    public static void registerPhoto(CameraAdapter adapter) {
        if (adapter.level() == CompatLevel.NATIVE) PHOTOS.add(0, adapter);
        else PHOTOS.add(adapter);
        CloseLook.LOGGER.info("Adaptador de fotografia registrado: {} ({})", adapter.id(), adapter.level());
    }

    private static boolean ownItem(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof DocumentItem || stack.getItem() instanceof CharacterSheetItem;
    }

    @Nullable
    public static BookAdapter book(ItemStack stack) {
        if (ownItem(stack)) return null;
        for (BookAdapter a : BOOKS) {
            try {
                if (a.matches(stack)) return a;
            } catch (RuntimeException e) {
                CloseLook.LOGGER.warn("Adaptador de livro {} falhou ao reconhecer {}", a.id(), stack, e);
            }
        }
        return null;
    }

    @Nullable
    public static CameraAdapter photo(ItemStack stack) {
        if (ownItem(stack)) return null;
        for (CameraAdapter a : PHOTOS) {
            try {
                if (a.matches(stack)) return a;
            } catch (RuntimeException e) {
                CloseLook.LOGGER.warn("Adaptador de fotografia {} falhou ao reconhecer {}", a.id(), stack, e);
            }
        }
        return null;
    }

    /** Lê o livro protegendo contra falhas do adaptador. */
    @Nullable
    public static BookContent readBook(BookAdapter a, ItemStack stack) {
        try {
            return a.read(stack);
        } catch (RuntimeException e) {
            CloseLook.LOGGER.warn("Adaptador de livro {} falhou ao ler {}", a.id(), stack, e);
            return null;
        }
    }

    @Nullable
    public static byte[] readPhoto(CameraAdapter a, ItemStack stack) {
        return readPhoto(a, stack, null);
    }

    @Nullable
    public static byte[] readPhoto(CameraAdapter a, ItemStack stack, @Nullable net.minecraft.server.level.ServerPlayer player) {
        try {
            return a.png(stack, player);
        } catch (RuntimeException e) {
            CloseLook.LOGGER.warn("Adaptador de fotografia {} falhou ao ler {}", a.id(), stack, e);
            return null;
        }
    }

    /** Livro ou fotografia de outro mod que o Close Look sabe ler. */
    public static boolean isExternal(ItemStack stack) {
        return book(stack) != null || photo(stack) != null;
    }

    /** Nível de compatibilidade de qualquer item. */
    public static CompatLevel level(ItemStack stack) {
        BookAdapter b = book(stack);
        if (b != null) return b.level();
        CameraAdapter p = photo(stack);
        return p != null ? p.level() : CompatLevel.UNSUPPORTED;
    }
}
