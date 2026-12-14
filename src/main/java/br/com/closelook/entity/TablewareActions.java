package br.com.closelook.entity;

import br.com.closelook.item.CigarItem;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.TablewareItem;
import br.com.closelook.item.TablewareItem.Kind;
import br.com.closelook.world.Drink;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * O que a louça faz quando está na mesa (objeto deitado): pôr comida, temperar com o frasco, comer e beber sentado
 * sem tirar da mesa, encher e servir a jarra, pôr e tirar flor do vaso, guardar e pegar charutos, bater a cinza.
 */
public final class TablewareActions {
    private TablewareActions() {
    }

    /** Acima desta altura (em blocos, a partir da base) o clique na caixa aberta pega a tampa em pé. */
    public static final double LID_Y = 3.2 / 16.0;

    /** Sentado numa cadeira (ou qualquer assento/montaria): come e bebe direto da mesa. */
    public static boolean seated(Player p) {
        return p.isPassenger();
    }

    /** @return true se tratou o clique (o objeto continua na mesa). */
    public static boolean interact(PlacedCassetteEntity e, Player p, InteractionHand hand, ItemStack held, ItemStack here) {
        Kind k = TablewareItem.kind(here);
        // Garrafa na mesa: copo vazio na mão recebe uma dose; sentado, mão vazia, bebe no gargalo.
        if (here.getItem() instanceof br.com.closelook.item.LiquorItem l) {
            int n = br.com.closelook.item.LiquorItem.doses(here);
            if (held.getItem() instanceof DrinkwareItem && !Drink.filled(held) && n > 0) {
                ItemStack full = br.com.closelook.item.LiquorItem.pour(p, here, held);
                held.shrink(1);
                if (held.isEmpty()) p.setItemInHand(hand, full);
                else if (!p.getInventory().add(full)) p.drop(full, false);
                e.setStack(here);
                return true;
            }
            if (held.isEmpty() && seated(p) && n > 0) {
                br.com.closelook.item.LiquorItem.drink(p, l.liquor);
                if (!p.getAbilities().instabuild) br.com.closelook.item.LiquorItem.setDoses(here, n - 1);
                e.setStack(here);
                e.playSound(SoundEvents.GENERIC_DRINK, 0.7f, 0.9f);
                p.swing(hand, true);
                return true;
            }
            return false;
        }
        // Copo vazio na mesa, garrafa na mão: serve a dose ali mesmo.
        if (here.getItem() instanceof DrinkwareItem && !Drink.filled(here) && held.getItem() instanceof br.com.closelook.item.LiquorItem
                && br.com.closelook.item.LiquorItem.doses(held) > 0) {
            ItemStack b = held.getCount() > 1 ? held.split(1) : held;
            ItemStack full = br.com.closelook.item.LiquorItem.pour(p, b, here);
            if (b != held && !p.getInventory().add(b)) p.drop(b, false);
            e.setStack(full);
            return true;
        }
        // Sentado, mão vazia: come/bebe sem tirar da mesa (mesmo sem fome).
        if (held.isEmpty() && seated(p)) {
            if (here.getItem() instanceof DrinkwareItem && Drink.filled(here)) {
                DrinkwareItem.drink(p, here);
                e.setStack(here);
                e.playSound(SoundEvents.GENERIC_DRINK, 0.7f, 1f);
                p.swing(hand, true);
                return true;
            }
            if (k != null && k.holdsFood() && Drink.filled(here)) {
                TablewareItem.eat(p, here);
                e.setStack(here);
                soilCutleryNear(e, p);
                p.swing(hand, true);
                return true;
            }
        }
        // Agachado com prato, talheres, copo... no guardanapo: põe em cima dele, onde está olhando.
        if (k == Kind.NAPKIN && p.isShiftKeyDown() && PlacedCassetteEntity.placeable(held) && !PlacedCassetteEntity.isNapkin(held)) {
            if (p.level().isClientSide) return true;
            BlockPos below = BlockPos.containing(e.getX(), e.getY() - 0.01, e.getZ());
            double top = br.com.closelook.entity.DocumentPileEntity.supportTop(p.level(), below);
            if (Double.isNaN(top)) return true;
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            double plane = e.getY() + PlacedCassetteEntity.NAPKIN_HEIGHT;
            Vec3 at = Math.abs(look.y) < 1e-4 ? e.position() : eye.add(look.scale((plane - eye.y) / look.y));
            PlacedCassetteEntity.placeAt(p.level(), p, held, below, top, at);
            return true;
        }
        if (k == null) return cigarOnTable(e, p, held, here);
        switch (k) {
            case PLATE, BOWL -> {
                // Lugar arrumado: talheres e guardanapo vão para o prato (dentro dele, ou ao lado se já houver comida).
                String part = k != Kind.PLATE ? null : TablewareItem.is(held, Kind.CUTLERY) ? TablewareItem.SET_CUTLERY
                        : TablewareItem.is(held, Kind.NAPKIN) ? TablewareItem.SET_NAPKIN : null;
                if (part != null && TablewareItem.setPart(here, part).isEmpty()) {
                    TablewareItem.setPart(here, part, held);
                    if (!p.getAbilities().instabuild) held.shrink(1);
                    e.setStack(here);
                    e.playSound(part.equals(TablewareItem.SET_NAPKIN) ? SoundEvents.WOOL_PLACE : SoundEvents.CHAIN_PLACE, 0.4f, 1.7f);
                    return true;
                }
                // Mão vazia desmonta: talheres, guardanapo e, por fim, o prato (agachado, leva tudo junto).
                if (held.isEmpty() && !p.isShiftKeyDown() && TablewareItem.hasSet(here) && !Drink.filled(here)) {
                    ItemStack out = TablewareItem.takePart(here);
                    e.setStack(here);
                    p.setItemInHand(hand, out);
                    e.playSound(SoundEvents.ITEM_PICKUP, 0.4f, 1.4f);
                    return true;
                }
                if (LiquidVesselItem.pours(held) && Drink.filled(here)) {
                    if (LiquidVesselItem.seasonFrom(p, held, here)) e.setStack(here);
                    return true;
                }
                if (TablewareItem.isFood(held) && !Drink.filled(here) && !Drink.dirty(here)) {
                    if (TablewareItem.putFood(p, here, held)) e.setStack(here);
                    return true;
                }
            }
            case JUG -> {
                if (TablewareItem.servings(here) == 0 && Drink.pourable(held)) {
                    if (TablewareItem.fillJug(p, here, held)) e.setStack(here);
                    return true;
                }
                if (held.getItem() instanceof DrinkwareItem && !Drink.filled(held) && TablewareItem.servings(here) > 0) {
                    ItemStack full = TablewareItem.pour(p, here, held);
                    if (!full.isEmpty()) {
                        held.shrink(1);
                        if (held.isEmpty()) p.setItemInHand(hand, full);
                        else if (!p.getInventory().add(full)) p.drop(full, false);
                        e.setStack(here);
                    }
                    return true;
                }
            }
            case GLASS_VASE, CERAMIC_VASE -> {
                if (TablewareItem.isFlower(held) && TablewareItem.flower(here).isEmpty()) {
                    TablewareItem.setFlower(here, held);
                    if (!p.getAbilities().instabuild) held.shrink(1);
                    e.setStack(here);
                    e.playSound(SoundEvents.CROP_PLANTED, 0.8f, 1.2f);
                    return true;
                }
                // Como o vaso do Minecraft: mão vazia tira a flor (agachado, pega o vaso inteiro).
                if (held.isEmpty() && !p.isShiftKeyDown() && !TablewareItem.flower(here).isEmpty()) {
                    ItemStack flower = TablewareItem.flower(here);
                    TablewareItem.setFlower(here, ItemStack.EMPTY);
                    e.setStack(here);
                    p.setItemInHand(hand, flower);
                    e.playSound(SoundEvents.CROP_BREAK, 0.6f, 1.3f);
                    return true;
                }
            }
            case CIGAR_BOX -> {
                int n = TablewareItem.count(here, TablewareItem.CIGARS);
                boolean open = TablewareItem.isOpen(here);
                // Fechada: mão vazia abre. Aberta: clicar na tampa (em pé, atrás) fecha; dentro, tira um charuto.
                if (held.isEmpty() && !p.isShiftKeyDown() && (!open || e.lastHitY() > LID_Y || n == 0)) {
                    TablewareItem.setOpen(here, !open);
                    e.setStack(here);
                    e.playSound(open ? SoundEvents.WOODEN_TRAPDOOR_CLOSE : SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.4f, 1.5f);
                    return true;
                }
                if (!open) return false;
                if (held.is(br.com.closelook.registry.ModItems.CIGAR.get()) && CigarItem.puffs(held) == 0 && n < TablewareItem.BOX_CIGARS) {
                    int put = Math.min(held.getCount(), TablewareItem.BOX_CIGARS - n);
                    TablewareItem.setCount(here, TablewareItem.CIGARS, n + put);
                    if (!p.getAbilities().instabuild) held.shrink(put);
                    e.setStack(here);
                    e.playSound(SoundEvents.WOOD_PLACE, 0.4f, 1.6f);
                    return true;
                }
                if (held.isEmpty() && !p.isShiftKeyDown() && n > 0) {
                    TablewareItem.setCount(here, TablewareItem.CIGARS, n - 1);
                    e.setStack(here);
                    p.setItemInHand(hand, new ItemStack(br.com.closelook.registry.ModItems.CIGAR.get()));
                    e.playSound(SoundEvents.WOOD_HIT, 0.4f, 1.6f);
                    return true;
                }
            }
            case ASHTRAY -> {
                int n = TablewareItem.count(here, TablewareItem.BUTTS);
                if (held.getItem() instanceof CigarItem c && c.butt && n < TablewareItem.ASHTRAY_BUTTS) {
                    TablewareItem.addButt(here, held);
                    if (!p.getAbilities().instabuild) held.shrink(1);
                    e.setStack(here);
                    e.playSound(SoundEvents.FIRE_EXTINGUISH, 0.2f, 1.6f);
                    return true;
                }
                // Charuto aceso: fica apoiado no cinzeiro (bate a cinza e continua soltando fumaça).
                if (CigarItem.lit(held) && TablewareItem.resting(here).isEmpty()) {
                    TablewareItem.setResting(here, held);
                    held.shrink(1);
                    e.setStack(here);
                    if (p.level() instanceof net.minecraft.server.level.ServerLevel sl)
                        sl.sendParticles(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(), e.getX(), e.getY() + 0.08, e.getZ(), 4, 0.03, 0.01, 0.03, 0.0);
                    e.playSound(SoundEvents.SAND_HIT, 0.3f, 1.8f);
                    return true;
                }
                // Mão vazia: pega de volta o charuto apoiado (agachado, pega o cinzeiro inteiro).
                if (held.isEmpty() && !p.isShiftKeyDown() && !TablewareItem.resting(here).isEmpty()) {
                    p.setItemInHand(hand, TablewareItem.resting(here));
                    TablewareItem.setResting(here, ItemStack.EMPTY);
                    e.setStack(here);
                    e.playSound(SoundEvents.SAND_HIT, 0.3f, 1.4f);
                    return true;
                }
            }
            default -> {
            }
        }
        return false;
    }

    /** Charuto deitado na mesa: nada especial (clicar pega de volta). */
    private static boolean cigarOnTable(PlacedCassetteEntity e, Player p, ItemStack held, ItemStack here) {
        return false;
    }

    /** Comeu sentado: os talheres pertinho do prato ficam sujos. */
    private static void soilCutleryNear(PlacedCassetteEntity plate, Player p) {
        for (PlacedCassetteEntity o : plate.level().getEntitiesOfClass(PlacedCassetteEntity.class, plate.getBoundingBox().inflate(0.45))) {
            ItemStack s = o.stack();
            if (TablewareItem.is(s, Kind.CUTLERY) && !Drink.dirty(s)) {
                TablewareItem.soil(s, p);
                o.setStack(s);
            }
        }
    }
}
