package br.com.closelook.gametest;

import br.com.closelook.money.Money;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Só no ambiente de desenvolvimento, que não tem o Jack's Economy: itens com os mesmos nomes dos dele, para os testes
 * exercitarem a troca de verdade. No jogo instalado isto não faz nada.
 */
public final class JackStandIn {
    private JackStandIn() {
    }

    public static void register(IEventBus bus) {
        if (FMLLoader.isProduction() || ModList.get().isLoaded(Money.JACK)) return;
        DeferredRegister<Item> items = DeferredRegister.create(ForgeRegistries.ITEMS, Money.JACK);
        for (Money.Unit u : Money.UNITS) {
            items.register(u.id(), () -> new Item(new Item.Properties()));
            items.register(u.id() + "_stack", () -> new Item(new Item.Properties()));
        }
        items.register("check", () -> new Item(new Item.Properties()));
        items.register("wallet", () -> new Item(new Item.Properties().stacksTo(1)));
        items.register(bus);
    }
}
