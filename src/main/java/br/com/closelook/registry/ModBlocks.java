package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.block.InvestigationBoard2x2Block;
import br.com.closelook.block.InvestigationDeskBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, CloseLook.MODID);

    public static final RegistryObject<InvestigationDeskBlock> INVESTIGATION_DESK = BLOCKS.register("investigation_desk",
            () -> new InvestigationDeskBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f)
                    .sound(SoundType.WOOD).noOcclusion()));

    public static final RegistryObject<InvestigationBoard2x2Block> INVESTIGATION_BOARD = BLOCKS.register("investigation_board",
            () -> new InvestigationBoard2x2Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.5f)
                    .sound(SoundType.WOOD).noOcclusion().noCollission()));

    public static final RegistryObject<br.com.closelook.block.InvestigationBoard1x2Block> INVESTIGATION_BOARD_1X2 = BLOCKS.register("investigation_board_1x2",
            () -> new br.com.closelook.block.InvestigationBoard1x2Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.5f)
                    .sound(SoundType.WOOD).noOcclusion().noCollission()));

    public static final RegistryObject<br.com.closelook.block.InvestigationBoard2x4Block> INVESTIGATION_BOARD_2X4 = BLOCKS.register("investigation_board_2x4",
            () -> new br.com.closelook.block.InvestigationBoard2x4Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.5f)
                    .sound(SoundType.WOOD).noOcclusion().noCollission()));

    public static final RegistryObject<br.com.closelook.block.ArchiveBlock> ARCHIVE = BLOCKS.register("archive",
            () -> new br.com.closelook.block.ArchiveBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5f)
                    .sound(SoundType.WOOD).noOcclusion()));

    /** Gravador colocado no chão (o item é o próprio gravador portátil). */
    public static final RegistryObject<br.com.closelook.block.RecorderBlock> RECORDER = BLOCKS.register("portable_recorder",
            () -> new br.com.closelook.block.RecorderBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.8f)
                    .sound(SoundType.METAL).noOcclusion()));

    public static final RegistryObject<br.com.closelook.block.TapeDeckBlock> TAPE_DECK = BLOCKS.register("tape_deck",
            () -> new br.com.closelook.block.TapeDeckBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5f)
                    .sound(SoundType.METAL).noOcclusion()));

    public static final RegistryObject<br.com.closelook.block.TypewriterBlock> TYPEWRITER = BLOCKS.register("typewriter",
            () -> new br.com.closelook.block.TypewriterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5f)
                    .sound(SoundType.METAL).noOcclusion()));

    public static final RegistryObject<br.com.closelook.block.LabAnalyzerBlock> LAB_ANALYZER = BLOCKS.register("lab_analyzer",
            () -> new br.com.closelook.block.LabAnalyzerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5f, 1200f)
                    .sound(SoundType.METAL).noOcclusion().lightLevel(s -> s.getValue(br.com.closelook.block.LabAnalyzerBlock.WORKING) ? 7 : 0)));

    public static final RegistryObject<br.com.closelook.block.VintageLampBlock> VINTAGE_LAMP = BLOCKS.register("vintage_lamp",
            () -> new br.com.closelook.block.VintageLampBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.4f)
                    .sound(SoundType.GLASS).noOcclusion().lightLevel(s -> s.getValue(br.com.closelook.block.VintageLampBlock.LIT) ? 14 : 0)));

    public static final java.util.Map<br.com.closelook.block.SwivelChairBlock.Style, RegistryObject<br.com.closelook.block.SwivelChairBlock>> CHAIRS =
            new java.util.EnumMap<>(br.com.closelook.block.SwivelChairBlock.Style.class);

    static {
        for (br.com.closelook.block.SwivelChairBlock.Style st : br.com.closelook.block.SwivelChairBlock.Style.values())
            CHAIRS.put(st, BLOCKS.register(st.id, () -> new br.com.closelook.block.SwivelChairBlock(st, BlockBehaviour.Properties.of()
                    .mapColor(st == br.com.closelook.block.SwivelChairBlock.Style.WOODEN ? MapColor.WOOD : MapColor.COLOR_BLACK)
                    .strength(1.5f).sound(st == br.com.closelook.block.SwivelChairBlock.Style.WOODEN ? SoundType.WOOD : SoundType.METAL).noOcclusion())));
    }

    /** Madeiras vanilla das variantes de mesa e arquivo (a mesa original, de nogueira, continua existindo). */
    public static final java.util.List<String> WOODS = java.util.List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak",
            "mangrove", "cherry", "bamboo", "crimson", "warped");

    public static final java.util.Map<String, RegistryObject<InvestigationDeskBlock>> DESKS = new java.util.LinkedHashMap<>();

    static {
        for (String w : WOODS) {
            boolean nether = w.equals("crimson") || w.equals("warped");
            DESKS.put(w, BLOCKS.register(w + "_investigation_desk", () -> new InvestigationDeskBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(2.5f).sound(nether ? SoundType.NETHER_WOOD
                            : w.equals("bamboo") ? SoundType.BAMBOO_WOOD : w.equals("cherry") ? SoundType.CHERRY_WOOD : SoundType.WOOD)
                    .noOcclusion())));
        }
    }

    public static final java.util.Map<String, RegistryObject<br.com.closelook.block.ArchiveBlock>> ARCHIVES = new java.util.LinkedHashMap<>();

    static {
        for (String w : WOODS) {
            boolean nether = w.equals("crimson") || w.equals("warped");
            ARCHIVES.put(w, BLOCKS.register(w + "_archive", () -> new br.com.closelook.block.ArchiveBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(2.5f).sound(nether ? SoundType.NETHER_WOOD
                            : w.equals("bamboo") ? SoundType.BAMBOO_WOOD : w.equals("cherry") ? SoundType.CHERRY_WOOD : SoundType.WOOD)
                    .noOcclusion())));
        }
        ARCHIVES.put("metal", BLOCKS.register("metal_archive", () -> new br.com.closelook.block.ArchiveBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL).strength(3.5f, 6f).requiresCorrectToolForDrops().sound(SoundType.METAL).noOcclusion())));
    }

    /** Estantes de livros importados, uma de cada madeira. */
    public static final java.util.Map<String, RegistryObject<br.com.closelook.block.BookShelfBlock>> BOOK_SHELVES = new java.util.LinkedHashMap<>();

    static {
        for (String w : WOODS) {
            boolean nether = w.equals("crimson") || w.equals("warped");
            BOOK_SHELVES.put(w, BLOCKS.register(w + "_book_shelf", () -> new br.com.closelook.block.BookShelfBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(1.5f).sound(nether ? SoundType.NETHER_WOOD
                            : w.equals("bamboo") ? SoundType.BAMBOO_WOOD : w.equals("cherry") ? SoundType.CHERRY_WOOD : SoundType.WOOD)
                    .noOcclusion())));
        }
    }

    public static java.util.List<br.com.closelook.block.ArchiveBlock> allArchives() {
        java.util.List<br.com.closelook.block.ArchiveBlock> out = new java.util.ArrayList<>();
        out.add(ARCHIVE.get());
        for (var r : ARCHIVES.values()) out.add(r.get());
        return out;
    }

    /** Todas as mesas (original + variantes). */
    public static java.util.List<InvestigationDeskBlock> allDesks() {
        java.util.List<InvestigationDeskBlock> out = new java.util.ArrayList<>();
        out.add(INVESTIGATION_DESK.get());
        for (var r : DESKS.values()) out.add(r.get());
        return out;
    }

    private ModBlocks() {
    }
}
