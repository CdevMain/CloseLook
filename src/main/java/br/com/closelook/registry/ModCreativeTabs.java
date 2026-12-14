package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.item.LetterItem;
import br.com.closelook.item.TablewareItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import java.util.Map;
import java.util.function.Supplier;

/** As abas do criativo, uma por assunto. */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CloseLook.MODID);

    /** O que vai em cada aba. */
    private interface Fill {
        void into(CreativeModeTab.Output out);
    }

    private static RegistryObject<CreativeModeTab> last;

    private static RegistryObject<CreativeModeTab> tab(String id, Supplier<? extends ItemLike> icon, Fill fill) {
        RegistryObject<CreativeModeTab> before = last;
        return last = TABS.register(id, () -> {
            var b = CreativeModeTab.builder().title(Component.translatable("itemGroup.closelook" + (id.equals("main") ? "" : "." + id)))
                    .icon(() -> new ItemStack(icon.get())).displayItems((params, out) -> fill.into(out));
            if (before != null) b.withTabsBefore(before.getKey());
            return b.build();
        });
    }

    private static void all(CreativeModeTab.Output out, Map<?, ? extends Supplier<? extends Item>> items) {
        items.values().forEach(i -> out.accept(i.get()));
    }

    @SafeVarargs
    private static void all(CreativeModeTab.Output out, Supplier<? extends ItemLike>... items) {
        for (var i : items) out.accept(i.get());
    }

    /** Investigação: quadros, gravador, coleta. */
    public static final RegistryObject<CreativeModeTab> MAIN = tab("main", ModItems.PORTABLE_RECORDER, out -> {
        all(out, ModItems.INVESTIGATION_BOARD_1X2, ModItems.INVESTIGATION_BOARD, ModItems.INVESTIGATION_BOARD_2X4, ModItems.MAGNIFIER, ModItems.SAMPLE_COLLECTOR, ModItems.PORTABLE_RECORDER);
        all(out, ModItems.CASSETTES);
        all(out, ModItems.TAPE_DECK, ModItems.RECORDER_REMOTE);
    });
    public static final RegistryObject<CreativeModeTab> PAPERS = tab("papers", ModItems.DOCUMENT, out -> {
        all(out, ModItems.DOCUMENT, ModItems.CHARACTER_SHEET, ModItems.ARCHIVE_FOLDER, ModItems.REAL_BOOK, ModItems.LETTER);
        for (var style : new LetterItem.Style[]{LetterItem.Style.HEART, LetterItem.Style.FIRE}) {
            ItemStack l = new ItemStack(ModItems.LETTER.get());
            LetterItem.setLook(l, style, LetterItem.WHITE);
            out.accept(l);
        }
        all(out, ModItems.WAX_SEAL, ModItems.STAMP, ModItems.SIGNATURE_STAMP, ModItems.PAPER_ICON, ModItems.PENCIL, ModItems.PEN, ModItems.HIGHLIGHTER, ModItems.BOOKMARK, ModItems.TYPEWRITER);
    });
    public static final RegistryObject<CreativeModeTab> FURNITURE = tab("furniture", ModItems.INVESTIGATION_DESK, out -> {
        all(out, ModItems.INVESTIGATION_DESK);
        all(out, ModItems.DESKS);
        all(out, ModItems.CHAIRS);
        all(out, ModItems.ARCHIVE);
        all(out, ModItems.ARCHIVES);
        all(out, ModItems.BOOK_SHELVES);
        all(out, br.com.closelook.carry.Carry.METAL_SHELF_ITEM, ModItems.VINTAGE_LAMP, ModItems.PHOTO_FRAME_WALL, ModItems.PHOTO_FRAME_DESK);
    });
    public static final RegistryObject<CreativeModeTab> LAB = tab("lab", br.com.closelook.lab.Lab.MICROSCOPE_ITEM, out -> {
        all(out, ModItems.LAB_ANALYZER);
        br.com.closelook.lab.Lab.creativeItems(out::accept);
        all(out, ModItems.TEST_TUBE, ModItems.SEASONING_VIAL);
    });
    public static final RegistryObject<CreativeModeTab> TABLE = tab("table", ModItems.LIQUOR.values().iterator().next(), out -> {
        all(out, ModItems.DRINKWARE);
        all(out, ModItems.LIQUOR);
        ModItems.TABLEWARE.forEach((k, i) -> {
            ItemStack st = new ItemStack(i.get());
            if (k == TablewareItem.Kind.CIGAR_BOX) TablewareItem.setCount(st, TablewareItem.CIGARS, TablewareItem.BOX_CIGARS);
            out.accept(st);
        });
        all(out, ModItems.CIGAR, ModItems.CIGAR_BUTT);
        all(out, ModItems.DESK_ITEMS);
    });
    public static final RegistryObject<CreativeModeTab> CASES = tab("cases", br.com.closelook.carry.Carry.CASE_ITEMS.get("briefcase"), out -> {
        br.com.closelook.carry.Carry.creativeItems(out::accept);
        br.com.closelook.money.Cash.creativeItems(out::accept);
    });

    private ModCreativeTabs() {
    }
}
