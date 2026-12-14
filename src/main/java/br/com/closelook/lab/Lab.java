package br.com.closelook.lab;

import br.com.closelook.CloseLook;
import br.com.closelook.item.SampleItem;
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

import java.util.function.Consumer;

/**
 * Microscópio, lâmina e centrífuga. Tudo novo do laboratório fica neste pacote (e em {@code client/lab}); o analisador,
 * as amostras e os laudos que já existiam continuam iguais.
 */
public final class Lab {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CloseLook.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CloseLook.MODID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, CloseLook.MODID);

    public static final RegistryObject<LabBenchBlock> MICROSCOPE = BLOCKS.register("microscope", () -> new LabBenchBlock(true, props()));
    public static final RegistryObject<LabBenchBlock> CENTRIFUGE = BLOCKS.register("centrifuge", () -> new LabBenchBlock(false, props()));
    public static final RegistryObject<Item> MICROSCOPE_ITEM = ITEMS.register("microscope", () -> new BlockItem(MICROSCOPE.get(), new Item.Properties()));
    public static final RegistryObject<Item> CENTRIFUGE_ITEM = ITEMS.register("centrifuge", () -> new BlockItem(CENTRIFUGE.get(), new Item.Properties()));
    public static final RegistryObject<SlideItem> SLIDE = ITEMS.register("glass_slide", () -> new SlideItem(new Item.Properties()));
    public static final RegistryObject<TestStripItem> TEST_STRIP = ITEMS.register("test_strip", () -> new TestStripItem(new Item.Properties()));

    public static final RegistryObject<TubeRackItem> TUBE_RACK = ITEMS.register("test_tube_rack", () -> new TubeRackItem(new Item.Properties()));
    public static final RegistryObject<DropperItem> DROPPER = ITEMS.register("dropper", () -> new DropperItem(new Item.Properties()));
    public static final RegistryObject<MedicalGuideItem> MEDICAL_GUIDE = ITEMS.register("medical_guide", () -> new MedicalGuideItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<GasCanisterItem> GAS_CANISTER = ITEMS.register("gas_canister", () -> new GasCanisterItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<SyringeItem> SYRINGE = ITEMS.register("syringe", () -> new SyringeItem(new Item.Properties()));
    public static final RegistryObject<PillItem> PILL = ITEMS.register("pill", () -> new PillItem(new Item.Properties()));
    public static final RegistryObject<BurnerBlock> BURNER = BLOCKS.register("burner",
            () -> new BurnerBlock(props().lightLevel(s -> s.getValue(BurnerBlock.LIT) ? 9 : 0)));
    public static final RegistryObject<Item> BURNER_ITEM = ITEMS.register("burner", () -> new BlockItem(BURNER.get(), new Item.Properties()));
    public static final RegistryObject<LabBinBlock> LAB_BIN = BLOCKS.register("lab_bin", () -> new LabBinBlock(props()));
    public static final RegistryObject<Item> LAB_BIN_ITEM = ITEMS.register("lab_bin", () -> new BlockItem(LAB_BIN.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<BurnerBlockEntity>> BURNER_BE = ENTITIES.register("burner",
            () -> BlockEntityType.Builder.of(BurnerBlockEntity::new, BURNER.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<MicroscopeBlockEntity>> MICROSCOPE_BE = ENTITIES.register("microscope",
            () -> BlockEntityType.Builder.of(MicroscopeBlockEntity::new, MICROSCOPE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<CentrifugeBlockEntity>> CENTRIFUGE_BE = ENTITIES.register("centrifuge",
            () -> BlockEntityType.Builder.of(CentrifugeBlockEntity::new, CENTRIFUGE.get()).build(null));

    public static final RegistryObject<MedicineItem> PILL_BOTTLE = ITEMS.register("pill_bottle", () -> new MedicineItem(MedicineItem.Kind.BOTTLE, new Item.Properties()));
    public static final RegistryObject<MedicineItem> MEDICINE_BOX = ITEMS.register("medicine_box", () -> new MedicineItem(MedicineItem.Kind.BOX, new Item.Properties()));
    public static final RegistryObject<MedicineItem> SYRUP_BOTTLE = ITEMS.register("syrup_bottle", () -> new MedicineItem(MedicineItem.Kind.SYRUP, new Item.Properties()));
    public static final RegistryObject<PharmacyBlock> PILL_PRESS = BLOCKS.register("pill_press", () -> new PharmacyBlock(true, props()));
    public static final RegistryObject<PharmacyBlock> STIRRER = BLOCKS.register("stirrer", () -> new PharmacyBlock(false, props()));
    public static final RegistryObject<Item> PILL_PRESS_ITEM = ITEMS.register("pill_press", () -> new BlockItem(PILL_PRESS.get(), new Item.Properties()));
    public static final RegistryObject<Item> STIRRER_ITEM = ITEMS.register("stirrer", () -> new BlockItem(STIRRER.get(), new Item.Properties()));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<PillPressBlockEntity>> PILL_PRESS_BE = ENTITIES.register("pill_press",
            () -> BlockEntityType.Builder.of(PillPressBlockEntity::new, PILL_PRESS.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<StirrerBlockEntity>> STIRRER_BE = ENTITIES.register("stirrer",
            () -> BlockEntityType.Builder.of(StirrerBlockEntity::new, STIRRER.get()).build(null));

    private Lab() {
    }

    private static BlockBehaviour.Properties props() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.2f).sound(SoundType.METAL).noOcclusion();
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
    }

    /** Pode ser preso a um papel: amostra colhida, lâmina ou tira de teste usada. */
    public static boolean attachable(ItemStack s) {
        return SampleItem.read(s) != null && s.getItem() instanceof SampleItem || s.getItem() instanceof SlideItem && !SlideItem.isEmpty(s)
                || s.getItem() instanceof TestStripItem && TestStripItem.used(s) || br.com.closelook.money.Money.is(s);
    }

    public static void creativeItems(Consumer<ItemStack> out) {
        out.accept(new ItemStack(SLIDE.get()));
        out.accept(new ItemStack(TEST_STRIP.get()));
        out.accept(new ItemStack(TUBE_RACK.get()));
        out.accept(new ItemStack(DROPPER.get()));
        out.accept(new ItemStack(SYRINGE.get()));
        out.accept(new ItemStack(BURNER_ITEM.get()));
        out.accept(new ItemStack(LAB_BIN_ITEM.get()));
        out.accept(new ItemStack(MICROSCOPE_ITEM.get()));
        out.accept(new ItemStack(CENTRIFUGE_ITEM.get()));
        out.accept(new ItemStack(STIRRER_ITEM.get()));
        out.accept(new ItemStack(PILL_PRESS_ITEM.get()));
        out.accept(new ItemStack(PILL_BOTTLE.get()));
        out.accept(new ItemStack(MEDICINE_BOX.get()));
        out.accept(new ItemStack(SYRUP_BOTTLE.get()));
        out.accept(new ItemStack(GAS_CANISTER.get()));
        out.accept(new ItemStack(MEDICAL_GUIDE.get()));
        // Remédios e injeções prontos, para quem monta a cena; no jogo, saem do laboratório.
        for (var e : java.util.List.of(net.minecraft.world.effect.MobEffects.POISON, net.minecraft.world.effect.MobEffects.CONFUSION, net.minecraft.world.effect.MobEffects.WITHER,
                net.minecraft.world.effect.MobEffects.WEAKNESS, net.minecraft.world.effect.MobEffects.BLINDNESS, net.minecraft.world.effect.MobEffects.HUNGER))
            for (Item i : new Item[]{SYRINGE.get(), PILL.get()}) {
                ItemStack s = new ItemStack(i), in = Chemistry.antidote(java.util.List.of(e));
                br.com.closelook.world.Drink.fill(s, in);
                // o comprimido não diz o que é: o daqui vem com rótulo
                if (i == PILL.get()) s.setHoverName(in.getHoverName());
                out.accept(s);
            }
    }
}
