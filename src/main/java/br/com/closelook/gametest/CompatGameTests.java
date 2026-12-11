package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.compat.CameraAdapter;
import br.com.closelook.compat.CompatLevel;
import br.com.closelook.compat.CompatRegistry;
import br.com.closelook.compat.CuriosAdapter;
import br.com.closelook.compat.CuriosInventoryAdapter;
import br.com.closelook.compat.ExternalStorageAdapter;
import br.com.closelook.compat.InventoryAdapter;
import br.com.closelook.core.LoreManager;
import br.com.closelook.lore.LoreStorage;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Fase 12: camada de compatibilidade (inventários, Curios, armazenamentos externos, níveis de suporte). */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class CompatGameTests {
    private static final String EMPTY = "empty";

    private CompatGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    @GameTest(template = EMPTY)
    public static void carriedItemsAreSeenEverywhere(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "Portador"));
        player.getInventory().clearContent();
        LoreStorage lore = new LoreStorage();
        ItemStack inHand = new ItemStack(Items.COMPASS), inBox = new ItemStack(Items.CLOCK);
        LoreManager.mark(lore, inHand, player.getUUID(), "Portador", BlockPos.ZERO, "minecraft:overworld", 1);
        LoreManager.mark(lore, inBox, player.getUUID(), "Portador", BlockPos.ZERO, "minecraft:overworld", 1);
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        CompoundTag be = new CompoundTag();
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        items.set(3, inBox);
        ContainerHelper.saveAllItems(be, items);
        BlockItem.setBlockEntityData(shulker, BlockEntityType.SHULKER_BOX, be);
        player.getInventory().add(inHand);
        player.getInventory().add(shulker);

        List<UUID> live = new ArrayList<>(), stored = new ArrayList<>();
        CompatRegistry.forEachCarried(player, (stack, isLive) -> {
            UUID id = LoreManager.idOf(stack);
            if (id != null) (isLive ? live : stored).add(id);
        });
        check(h, live.contains(LoreManager.idOf(inHand)), "item do inventário visto como pilha original");
        check(h, stored.contains(LoreManager.idOf(inBox)) && !live.contains(LoreManager.idOf(inBox)), "item dentro da caixa visto só para observação");

        // Curios simulado: o adaptador de inventário inclui os slots equipados.
        ItemStack ring = new ItemStack(Items.GOLD_NUGGET);
        LoreManager.mark(lore, ring, player.getUUID(), "Portador", BlockPos.ZERO, "minecraft:overworld", 1);
        CuriosAdapter fake = entity -> List.of(ring);
        InventoryAdapter curios = new CuriosInventoryAdapter(fake);
        List<UUID> worn = new ArrayList<>();
        curios.forEach(player, (stack, isLive) -> {
            if (isLive) worn.add(LoreManager.idOf(stack));
        });
        check(h, worn.contains(LoreManager.idOf(ring)) && curios.level() == CompatLevel.NATIVE, "slots do Curios rastreados");
        player.getInventory().clearContent();
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void optionalIntegrationsNeverBlockLoading(GameTestHelper h) {
        CompatRegistry.loadOptional();
        CompatRegistry.loadOptional();
        boolean curiosLoaded = ModList.get().isLoaded(CompatRegistry.CURIOS);
        check(h, curiosLoaded || CompatRegistry.curios() == null, "sem Curios instalado, nenhuma integração do Curios é ativada");
        check(h, CompatRegistry.inventories().stream().anyMatch(a -> a.level() == CompatLevel.NATIVE)
                && CompatRegistry.inventories().stream().anyMatch(a -> a.level() == CompatLevel.GENERIC), "inventário nativo e genérico registrados");
        check(h, !CompatRegistry.books().isEmpty() && !CompatRegistry.cameras().isEmpty(), "livros e câmeras continuam registrados");

        InventoryAdapter failing = new InventoryAdapter() {
            public String id() { return "teste:quebrado"; }
            public CompatLevel level() { return CompatLevel.GENERIC; }
            public void forEach(net.minecraft.server.level.ServerPlayer p, StackVisitor v) { throw new IllegalStateException("adaptador com defeito"); }
        };
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "Teste"));
        int before = CompatRegistry.inventories().size();
        CompatRegistry.registerInventory(failing);
        int[] seen = {0};
        player.getInventory().add(new ItemStack(Items.STICK));
        CompatRegistry.forEachCarried(player, (s, l) -> seen[0]++);
        check(h, seen[0] > 0, "adaptador com defeito não impede os outros");
        check(h, CompatRegistry.inventories().size() == before + 1, "registro aceito");
        player.getInventory().clearContent();

        CameraAdapter none = CompatRegistry.photo(new ItemStack(Items.STONE));
        check(h, none == null && CompatRegistry.level(new ItemStack(Items.STONE)) == CompatLevel.UNSUPPORTED, "item comum não suportado");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void externalStorageIsRecognized(GameTestHelper h) {
        BlockPos chest = new BlockPos(1, 2, 1), barrel = new BlockPos(2, 2, 1), stone = new BlockPos(3, 2, 1);
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(barrel, Blocks.HOPPER);
        h.setBlock(stone, Blocks.STONE);
        ExternalStorageAdapter a = CompatRegistry.storage(h.getBlockEntity(chest));
        check(h, a != null && a.level() == CompatLevel.NATIVE, "baú é armazenamento nativo");
        check(h, CompatRegistry.storage(h.getBlockEntity(barrel)) != null, "funil é armazenamento");
        check(h, CompatRegistry.storage(h.getBlockEntity(stone)) == null, "pedra não é armazenamento");
        var generic = CompatRegistry.storages().stream().filter(s -> s.level() == CompatLevel.GENERIC).findFirst().orElse(null);
        check(h, generic != null && generic.matches(h.getBlockEntity(chest)), "capability do Forge reconhece inventários de qualquer mod");
        var c = (net.minecraft.world.Container) h.getBlockEntity(chest);
        c.setItem(0, new ItemStack(Items.PAPER, 3));
        int[] n = {0};
        generic.forEach(h.getBlockEntity(chest), s -> n[0] += s.getCount());
        check(h, n[0] == 3, "conteúdo lido pela capability");
        h.succeed();
    }
}
