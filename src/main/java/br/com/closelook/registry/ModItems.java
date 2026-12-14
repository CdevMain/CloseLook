package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.PortableRecorderItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, CloseLook.MODID);

    public static final RegistryObject<BlockItem> INVESTIGATION_DESK = ITEMS.register("investigation_desk",
            () -> new BlockItem(ModBlocks.INVESTIGATION_DESK.get(), new Item.Properties()));

    public static final RegistryObject<BlockItem> INVESTIGATION_BOARD_1X2 = ITEMS.register("investigation_board_1x2",
            () -> new BlockItem(ModBlocks.INVESTIGATION_BOARD_1X2.get(), new Item.Properties()));
    public static final RegistryObject<BlockItem> INVESTIGATION_BOARD_2X4 = ITEMS.register("investigation_board_2x4",
            () -> new BlockItem(ModBlocks.INVESTIGATION_BOARD_2X4.get(), new Item.Properties()));

    public static final java.util.Map<String, RegistryObject<BlockItem>> DESKS = new java.util.LinkedHashMap<>();

    static {
        ModBlocks.DESKS.forEach((w, b) -> DESKS.put(w, ITEMS.register(w + "_investigation_desk",
                () -> new BlockItem(b.get(), new Item.Properties()))));
    }

    public static final RegistryObject<BlockItem> INVESTIGATION_BOARD = ITEMS.register("investigation_board",
            () -> new BlockItem(ModBlocks.INVESTIGATION_BOARD.get(), new Item.Properties()));

    public static final RegistryObject<PortableRecorderItem> PORTABLE_RECORDER = ITEMS.register("portable_recorder",
            () -> new PortableRecorderItem(ModBlocks.RECORDER.get(), new Item.Properties().stacksTo(1)));

    public static final java.util.Map<br.com.closelook.audio.CassetteTier, RegistryObject<br.com.closelook.item.CassetteItem>> CASSETTES =
            new java.util.EnumMap<>(br.com.closelook.audio.CassetteTier.class);

    static {
        for (br.com.closelook.audio.CassetteTier t : br.com.closelook.audio.CassetteTier.values())
            CASSETTES.put(t, ITEMS.register(t.itemName, () -> new br.com.closelook.item.CassetteItem(t, new Item.Properties().stacksTo(16))));
    }

    public static final RegistryObject<BlockItem> TAPE_DECK = ITEMS.register("tape_deck",
            () -> new BlockItem(ModBlocks.TAPE_DECK.get(), new Item.Properties()));

    public static final RegistryObject<br.com.closelook.item.PhotoFrameItem> PHOTO_FRAME_WALL = ITEMS.register("photo_frame_wall",
            () -> new br.com.closelook.item.PhotoFrameItem(true, new Item.Properties().stacksTo(16)));

    public static final RegistryObject<br.com.closelook.item.PhotoFrameItem> PHOTO_FRAME_DESK = ITEMS.register("photo_frame_desk",
            () -> new br.com.closelook.item.PhotoFrameItem(false, new Item.Properties().stacksTo(16)));

    public static final RegistryObject<BlockItem> VINTAGE_LAMP = ITEMS.register("vintage_lamp",
            () -> new BlockItem(ModBlocks.VINTAGE_LAMP.get(), new Item.Properties()));

    public static final java.util.Map<br.com.closelook.block.SwivelChairBlock.Style, RegistryObject<BlockItem>> CHAIRS =
            new java.util.EnumMap<>(br.com.closelook.block.SwivelChairBlock.Style.class);

    static {
        for (br.com.closelook.block.SwivelChairBlock.Style st : br.com.closelook.block.SwivelChairBlock.Style.values())
            CHAIRS.put(st, ITEMS.register(st.id, () -> new BlockItem(ModBlocks.CHAIRS.get(st).get(), new Item.Properties())));
    }

    public static final java.util.Map<br.com.closelook.item.DrinkwareItem.Kind, RegistryObject<br.com.closelook.item.DrinkwareItem>> DRINKWARE =
            new java.util.EnumMap<>(br.com.closelook.item.DrinkwareItem.Kind.class);

    static {
        for (br.com.closelook.item.DrinkwareItem.Kind k : br.com.closelook.item.DrinkwareItem.Kind.values())
            DRINKWARE.put(k, ITEMS.register(k.id, () -> new br.com.closelook.item.DrinkwareItem(k, new Item.Properties().stacksTo(16))));
    }

    /** Louça e objetos de mesa (prato, pote, talheres, guardanapo, vasos, jarra, cinzeiro, caixa de charutos). */
    public static final java.util.Map<br.com.closelook.item.TablewareItem.Kind, RegistryObject<br.com.closelook.item.TablewareItem>> TABLEWARE =
            new java.util.EnumMap<>(br.com.closelook.item.TablewareItem.Kind.class);

    static {
        for (br.com.closelook.item.TablewareItem.Kind k : br.com.closelook.item.TablewareItem.Kind.values())
            TABLEWARE.put(k, ITEMS.register(k.id, () -> new br.com.closelook.item.TablewareItem(k, new Item.Properties())));
    }

    /** Garrafas de bebida alcoólica (vinho, whisky, vodka, rum, gin, cachaça, tequila, cerveja). */
    public static final java.util.Map<br.com.closelook.item.LiquorItem.Liquor, RegistryObject<br.com.closelook.item.LiquorItem>> LIQUOR =
            new java.util.EnumMap<>(br.com.closelook.item.LiquorItem.Liquor.class);

    static {
        for (br.com.closelook.item.LiquorItem.Liquor l : br.com.closelook.item.LiquorItem.Liquor.values())
            LIQUOR.put(l, ITEMS.register(l.id, () -> new br.com.closelook.item.LiquorItem(l, new Item.Properties().stacksTo(16))));
    }

    public static final RegistryObject<br.com.closelook.item.CigarItem> CIGAR = ITEMS.register("cigar",
            () -> new br.com.closelook.item.CigarItem(false, new Item.Properties()));
    public static final RegistryObject<br.com.closelook.item.CigarItem> CIGAR_BUTT = ITEMS.register("cigar_butt",
            () -> new br.com.closelook.item.CigarItem(true, new Item.Properties()));

    public static final RegistryObject<br.com.closelook.item.LiquidVesselItem> TEST_TUBE = ITEMS.register("test_tube",
            () -> new br.com.closelook.item.LiquidVesselItem(false, new Item.Properties().stacksTo(16)));
    public static final RegistryObject<br.com.closelook.item.LiquidVesselItem> SEASONING_VIAL = ITEMS.register("seasoning_vial",
            () -> new br.com.closelook.item.LiquidVesselItem(true, new Item.Properties().stacksTo(16)));
    public static final RegistryObject<br.com.closelook.item.SampleItem> SAMPLE = ITEMS.register("sample",
            () -> new br.com.closelook.item.SampleItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<br.com.closelook.item.LabReportItem> LAB_REPORT = ITEMS.register("lab_report",
            () -> new br.com.closelook.item.LabReportItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<BlockItem> TYPEWRITER = ITEMS.register("typewriter",
            () -> new BlockItem(ModBlocks.TYPEWRITER.get(), new Item.Properties()));

    public static final RegistryObject<br.com.closelook.item.LetterItem> LETTER = ITEMS.register("letter",
            () -> new br.com.closelook.item.LetterItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<br.com.closelook.item.WaxSealItem> WAX_SEAL = ITEMS.register("wax_seal",
            () -> new br.com.closelook.item.WaxSealItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<br.com.closelook.item.LabAnalyzerItem> LAB_ANALYZER = ITEMS.register("lab_analyzer",
            () -> new br.com.closelook.item.LabAnalyzerItem(ModBlocks.LAB_ANALYZER.get(), new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistryObject<br.com.closelook.item.SampleCollectorItem> SAMPLE_COLLECTOR = ITEMS.register("sample_collector",
            () -> new br.com.closelook.item.SampleCollectorItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<br.com.closelook.item.PencilItem> PENCIL = ITEMS.register("pencil",
            () -> new br.com.closelook.item.PencilItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<br.com.closelook.item.RealBookItem> REAL_BOOK = ITEMS.register("real_book",
            () -> new br.com.closelook.item.RealBookItem(new Item.Properties()));
    public static final RegistryObject<br.com.closelook.item.WritingToolItem> PEN = ITEMS.register("pen",
            () -> new br.com.closelook.item.WritingToolItem("pen", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<br.com.closelook.item.WritingToolItem> HIGHLIGHTER = ITEMS.register("highlighter",
            () -> new br.com.closelook.item.WritingToolItem("highlighter", new Item.Properties().stacksTo(1)));
    public static final RegistryObject<br.com.closelook.item.WritingToolItem> BOOKMARK = ITEMS.register("bookmark",
            () -> new br.com.closelook.item.WritingToolItem("bookmark", new Item.Properties().stacksTo(16)));

    /** Porta-lápis, almofada de carimbo e porta-copos. */
    public static final java.util.Map<br.com.closelook.item.DeskItem.Kind, RegistryObject<br.com.closelook.item.DeskItem>> DESK_ITEMS =
            new java.util.EnumMap<>(br.com.closelook.item.DeskItem.Kind.class);

    static {
        for (br.com.closelook.item.DeskItem.Kind k : br.com.closelook.item.DeskItem.Kind.values())
            DESK_ITEMS.put(k, ITEMS.register(k.id, () -> new br.com.closelook.item.DeskItem(k, new Item.Properties())));
    }

    public static final RegistryObject<br.com.closelook.item.RecorderRemoteItem> RECORDER_REMOTE = ITEMS.register("recorder_remote",
            () -> new br.com.closelook.item.RecorderRemoteItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<br.com.closelook.item.StampItem> STAMP = ITEMS.register("stamp",
            () -> new br.com.closelook.item.StampItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<br.com.closelook.item.PaperIconItem> PAPER_ICON = ITEMS.register("paper_icon",
            () -> new br.com.closelook.item.PaperIconItem(new Item.Properties()));

    public static final RegistryObject<br.com.closelook.item.StampItem> SIGNATURE_STAMP = ITEMS.register("signature_stamp",
            () -> new br.com.closelook.item.StampItem(br.com.closelook.document.StampDesign.Shape.SIGNATURE, new Item.Properties().stacksTo(16)));

    public static final RegistryObject<br.com.closelook.item.MagnifierItem> MAGNIFIER = ITEMS.register("magnifier",
            () -> new br.com.closelook.item.MagnifierItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<DocumentItem> DOCUMENT = ITEMS.register("document",
            () -> new DocumentItem(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<br.com.closelook.item.CharacterSheetItem> CHARACTER_SHEET = ITEMS.register("character_sheet",
            () -> new br.com.closelook.item.CharacterSheetItem(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<BlockItem> ARCHIVE = ITEMS.register("archive",
            () -> new BlockItem(ModBlocks.ARCHIVE.get(), new Item.Properties()));

    public static final RegistryObject<br.com.closelook.item.ArchiveFolderItem> ARCHIVE_FOLDER = ITEMS.register("archive_folder",
            () -> new br.com.closelook.item.ArchiveFolderItem(new Item.Properties().stacksTo(16)));

    public static final java.util.Map<String, RegistryObject<BlockItem>> ARCHIVES = new java.util.LinkedHashMap<>();

    static {
        ModBlocks.ARCHIVES.forEach((w, b) -> ARCHIVES.put(w, ITEMS.register(w + "_archive",
                () -> new BlockItem(b.get(), new Item.Properties()))));
    }

    public static final java.util.Map<String, RegistryObject<BlockItem>> BOOK_SHELVES = new java.util.LinkedHashMap<>();

    static {
        ModBlocks.BOOK_SHELVES.forEach((w, b) -> BOOK_SHELVES.put(w, ITEMS.register(w + "_book_shelf",
                () -> new BlockItem(b.get(), new Item.Properties()))));
    }

    private ModItems() {
    }
}
