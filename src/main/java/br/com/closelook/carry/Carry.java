package br.com.closelook.carry;

import br.com.closelook.CloseLook;
import br.com.closelook.lab.SyncedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Caixas levadas com as duas mãos, bolsa, maletas e a prateleira de metal. */
public final class Carry {
    /** Tipos de recipiente. {@code locks}: tem senha, fica em pé ou deitado e só abre no chão. */
    public enum Kind {
        BOX(27, false, false), BAG(18, false, true), BRIEFCASE(27, true, true), SECURE(27, true, false);

        public final int slots;
        public final boolean locks, dyes;

        Kind(int slots, boolean locks, boolean dyes) {
            this.slots = slots;
            this.locks = locks;
            this.dyes = dyes;
        }
    }

    public static final String[] CRATES = {"gray_crate", "blue_crate", "red_crate", "orange_crate", "beige_crate"};
    public static final int LEATHER = 0x8A5A34;

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CloseLook.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CloseLook.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CloseLook.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, CloseLook.MODID);

    public static final Map<String, RegistryObject<CaseBlock>> CASES = new LinkedHashMap<>();
    public static final Map<String, RegistryObject<CaseItem>> CASE_ITEMS = new LinkedHashMap<>();

    static {
        for (String c : CRATES) add(c, Kind.BOX);
        add("duffel_bag", Kind.BAG);
        add("briefcase", Kind.BRIEFCASE);
        add("secure_case", Kind.SECURE);
    }

    private static void add(String id, Kind k) {
        RegistryObject<CaseBlock> b = BLOCKS.register(id, () -> new CaseBlock(k, BlockBehaviour.Properties.of()
                .mapColor(k == Kind.SECURE ? MapColor.SNOW : MapColor.COLOR_BROWN).strength(0.8f)
                .sound(k == Kind.BAG ? SoundType.WOOL : k == Kind.BRIEFCASE ? SoundType.WOOD : SoundType.METAL).noOcclusion().noLootTable()));
        CASES.put(id, b);
        CASE_ITEMS.put(id, ITEMS.register(id, () -> k.dyes ? new CaseItem.Dyed(b.get(), new Item.Properties().stacksTo(1)) : new CaseItem(b.get(), new Item.Properties().stacksTo(1))));
    }

    public static final RegistryObject<MetalShelfBlock> METAL_SHELF = BLOCKS.register("metal_shelf", () -> new MetalShelfBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(2f, 6f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> METAL_SHELF_ITEM = ITEMS.register("metal_shelf", () -> new BlockItem(METAL_SHELF.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<CaseBlockEntity>> CASE_BE = ENTITIES.register("case",
            () -> BlockEntityType.Builder.of(CaseBlockEntity::new, CASES.values().stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<MetalShelfBlockEntity>> SHELF_BE = ENTITIES.register("metal_shelf",
            () -> BlockEntityType.Builder.of(MetalShelfBlockEntity::new, METAL_SHELF.get()).build(null));

    public static final RegistryObject<MenuType<CaseMenu>> CASE_MENU = MENUS.register("case", () -> IForgeMenuType.create(CaseMenu::client));

    private Carry() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }

    public static void creativeItems(Consumer<ItemStack> out) {
        CASE_ITEMS.values().forEach(i -> out.accept(new ItemStack(i.get())));
        ItemStack black = new ItemStack(CASE_ITEMS.get("briefcase").get());
        ((CaseItem.Dyed) black.getItem()).setColor(black, 0x26262B);
        out.accept(black);
        // Prontas para uma cena: com o que o Bob Effects tiver.
        for (String id : new String[]{"duffel_bag", "briefcase"}) {
            ItemStack s = packed(id, "bobeffects:crystal", "bobeffects:candy", "bobeffects:dried_mistleaf", "bobeffects:cigarette", "bobeffects:rolling_paper");
            if (CaseItem.filled(s)) out.accept(s);
        }
    }

    /** Uma já com estas coisas dentro, 16 de cada; o que não existe neste jogo fica de fora. */
    public static ItemStack packed(String id, String... what) {
        ItemStack s = new ItemStack(CASE_ITEMS.get(id).get());
        var items = net.minecraft.core.NonNullList.withSize(CASE_ITEMS.get(id).get().kind.slots, ItemStack.EMPTY);
        int n = 0;
        for (String w : what) {
            var key = new net.minecraft.resources.ResourceLocation(w);
            if (!ForgeRegistries.ITEMS.containsKey(key)) continue;
            ItemStack x = new ItemStack(ForgeRegistries.ITEMS.getValue(key));
            x.setCount(Math.min(16, x.getMaxStackSize()));
            items.set(n++, x);
        }
        if (n > 0) BlockItem.setBlockEntityData(s, CASE_BE.get(), net.minecraft.world.ContainerHelper.saveAllItems(new net.minecraft.nbt.CompoundTag(), items));
        return s;
    }
}
