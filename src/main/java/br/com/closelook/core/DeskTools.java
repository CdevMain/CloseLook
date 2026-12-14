package br.com.closelook.core;

import br.com.closelook.book.BookMark;
import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.item.DeskItem;
import br.com.closelook.registry.ModItems;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Ferramentas de escrita ao alcance de quem lê: as do inventário e as que estão na mesa por perto — dentro do
 * porta-lápis, apoiadas na almofada de carimbo ou deitadas. Vale dos dois lados (o conteúdo vai no item da entidade).
 */
public final class DeskTools {
    /** Distância (em blocos) em que o que está na mesa conta como se estivesse no inventário. */
    public static final double REACH = 3.0;

    private DeskTools() {
    }

    private static List<PlacedCassetteEntity> near(Player p) {
        return p.level().getEntitiesOfClass(PlacedCassetteEntity.class, p.getBoundingBox().inflate(REACH),
                e -> !e.isRemoved() && e.distanceToSqr(p) <= (REACH + 0.5) * (REACH + 0.5));
    }

    /** Todas as ferramentas ao alcance que passam no filtro. */
    public static List<ItemStack> all(Player p, Predicate<ItemStack> filter) {
        List<ItemStack> out = new ArrayList<>();
        if (p == null) return out;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty() && filter.test(inv.getItem(i))) out.add(inv.getItem(i));
        for (PlacedCassetteEntity e : near(p)) {
            if (!e.stack().isEmpty() && filter.test(e.stack())) out.add(e.stack());
            for (ItemStack s : DeskItem.contents(e.stack())) if (filter.test(s)) out.add(s);
        }
        return out;
    }

    public static boolean has(Player p, Predicate<ItemStack> filter) {
        return !all(p, filter).isEmpty();
    }

    public static boolean hasScissors(Player p) {
        return has(p, s -> s.getItem() instanceof ShearsItem);
    }

    public static boolean hasTool(Player p, BookMark.Tool t) {
        return has(p, s -> switch (t) {
            case PENCIL -> s.is(ModItems.PENCIL.get());
            case PEN -> s.is(ModItems.PEN.get());
            case HIGHLIGHTER -> s.is(ModItems.HIGHLIGHTER.get());
        });
    }

    /** Gasta uma unidade (primeiro do inventário, depois do porta-lápis). No criativo não gasta, mas precisa ter. */
    public static boolean take(Player p, Predicate<ItemStack> filter) {
        boolean free = p.getAbilities().instabuild;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || !filter.test(s)) continue;
            if (!free) s.shrink(1);
            return true;
        }
        for (PlacedCassetteEntity e : near(p)) {
            List<ItemStack> in = DeskItem.contents(e.stack());
            for (int i = 0; i < in.size(); i++) {
                if (!filter.test(in.get(i))) continue;
                if (!free) {
                    in.get(i).shrink(1);
                    if (in.get(i).isEmpty()) in.remove(i);
                    ItemStack holder = e.stack().copy();
                    DeskItem.setContents(holder, in);
                    e.setStack(holder);
                }
                return true;
            }
        }
        return false;
    }
}
