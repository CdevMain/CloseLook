package br.com.closelook.registry;

import br.com.closelook.CloseLook;
import br.com.closelook.menu.RecorderMenu;
import br.com.closelook.menu.TapeDeckMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, CloseLook.MODID);

    public static final RegistryObject<MenuType<RecorderMenu>> RECORDER = MENUS.register("recorder",
            () -> IForgeMenuType.create(RecorderMenu::client));
    public static final RegistryObject<MenuType<TapeDeckMenu>> TAPE_DECK = MENUS.register("tape_deck",
            () -> IForgeMenuType.create(TapeDeckMenu::client));

    private ModMenus() {
    }
}
