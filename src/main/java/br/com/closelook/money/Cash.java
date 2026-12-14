package br.com.closelook.money;

import br.com.closelook.CloseLook;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Fichas de cassino, maço de notas e a máquina de troca. */
public final class Cash {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CloseLook.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CloseLook.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CloseLook.MODID);

    /** Uma ficha para cada valor do Jack's Economy: {@code chip_<centavos>}. */
    public static final Map<Money.Unit, RegistryObject<Item>> CHIPS = new LinkedHashMap<>();

    static {
        for (int i = Money.UNITS.size() - 1; i >= 0; i--) {
            Money.Unit u = Money.UNITS.get(i);
            CHIPS.put(u, ITEMS.register("chip_" + u.cents(), () -> new ChipItem(u)));
        }
    }

    public static final RegistryObject<Item> BUNDLE = ITEMS.register("money_bundle", () -> new BundleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<ExchangerBlock> EXCHANGER = BLOCKS.register("chip_exchanger", () -> new ExchangerBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL).strength(2.5f, 6f).sound(SoundType.METAL).noOcclusion()));
    public static final RegistryObject<Item> EXCHANGER_ITEM = ITEMS.register("chip_exchanger", () -> new BlockItem(EXCHANGER.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<ExchangerBlockEntity>> EXCHANGER_BE = ENTITIES.register("chip_exchanger",
            () -> BlockEntityType.Builder.of(ExchangerBlockEntity::new, EXCHANGER.get()).build(null));

    private Cash() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }

    public static void creativeItems(Consumer<ItemStack> out) {
        out.accept(new ItemStack(EXCHANGER_ITEM.get()));
        CHIPS.values().forEach(c -> out.accept(new ItemStack(c.get())));
    }
}
