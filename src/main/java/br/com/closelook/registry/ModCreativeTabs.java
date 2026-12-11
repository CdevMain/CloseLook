package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CloseLook.MODID);

    public static final RegistryObject<CreativeModeTab> MAIN = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.closelook"))
            .icon(() -> new ItemStack(ModItems.PORTABLE_RECORDER.get()))
            .displayItems((params, out) -> {
                out.accept(ModItems.INVESTIGATION_DESK.get());
                ModItems.DESKS.values().forEach(i -> out.accept(i.get()));
                out.accept(ModItems.INVESTIGATION_BOARD_1X2.get());
                out.accept(ModItems.INVESTIGATION_BOARD.get());
                out.accept(ModItems.INVESTIGATION_BOARD_2X4.get());
                out.accept(ModItems.PORTABLE_RECORDER.get());
                ModItems.CASSETTES.values().forEach(c -> out.accept(c.get()));
                out.accept(ModItems.TAPE_DECK.get());
                out.accept(ModItems.SIGNATURE_STAMP.get());
                out.accept(ModItems.MAGNIFIER.get());
                out.accept(ModItems.RECORDER_REMOTE.get());
                out.accept(ModItems.PENCIL.get());
                ModItems.DRINKWARE.values().forEach(c -> out.accept(c.get()));
                out.accept(ModItems.SAMPLE_COLLECTOR.get());
                out.accept(ModItems.TEST_TUBE.get());
                out.accept(ModItems.SEASONING_VIAL.get());
                out.accept(ModItems.LAB_ANALYZER.get());
                ModItems.TABLEWARE.forEach((k, i) -> {
                    var st = new net.minecraft.world.item.ItemStack(i.get());
                    if (k == br.com.closelook.item.TablewareItem.Kind.CIGAR_BOX)
                        br.com.closelook.item.TablewareItem.setCount(st, br.com.closelook.item.TablewareItem.CIGARS, br.com.closelook.item.TablewareItem.BOX_CIGARS);
                    out.accept(st);
                });
                ModItems.LIQUOR.values().forEach(i -> out.accept(i.get()));
                out.accept(ModItems.CIGAR.get());
                out.accept(ModItems.CIGAR_BUTT.get());
                out.accept(ModItems.TYPEWRITER.get());
                out.accept(ModItems.LETTER.get());
                for (var style : new br.com.closelook.item.LetterItem.Style[]{br.com.closelook.item.LetterItem.Style.HEART, br.com.closelook.item.LetterItem.Style.FIRE}) {
                    var l = new net.minecraft.world.item.ItemStack(ModItems.LETTER.get());
                    br.com.closelook.item.LetterItem.setLook(l, style, br.com.closelook.item.LetterItem.WHITE);
                    out.accept(l);
                }
                out.accept(ModItems.WAX_SEAL.get());
                out.accept(ModItems.PHOTO_FRAME_WALL.get());
                out.accept(ModItems.PHOTO_FRAME_DESK.get());
                out.accept(ModItems.VINTAGE_LAMP.get());
                ModItems.CHAIRS.values().forEach(c -> out.accept(c.get()));
                out.accept(ModItems.DOCUMENT.get());
                out.accept(ModItems.STAMP.get());
                out.accept(ModItems.CHARACTER_SHEET.get());
                out.accept(ModItems.ARCHIVE.get());
                ModItems.ARCHIVES.values().forEach(i -> out.accept(i.get()));
                out.accept(ModItems.ARCHIVE_FOLDER.get());
            })
            .build());

    private ModCreativeTabs() {
    }
}
