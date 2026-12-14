package br.com.closelook.event;

import br.com.closelook.CloseLook;
import br.com.closelook.world.Washing;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lavar a louça suja: clique numa pia (de qualquer mod), num caldeirão com água ou na água. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TablewareEvents {
    private TablewareEvents() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        ItemStack held = e.getItemStack();
        BlockPos pos = e.getPos();
        // Coletor num bolo, torta ou caldeirão: colhe a amostra em vez de comer a fatia.
        if (held.getItem() instanceof br.com.closelook.item.SampleCollectorItem) {
            ItemStack dish = br.com.closelook.core.LabService.dishAt(e.getLevel(), pos);
            if (dish.isEmpty()) return;
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp)
                br.com.closelook.core.LabService.collectFrom(sp, held, dish, dish.isEdible() || !(dish.getItem() instanceof net.minecraft.world.item.PotionItem
                        || dish.is(net.minecraft.world.item.Items.LAVA_BUCKET)) ? br.com.closelook.item.SampleItem.Source.DISH : br.com.closelook.item.SampleItem.Source.POOL);
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
            return;
        }
        // Item com a etiqueta closelook:placeable: agachado, deita ali (a não ser que seja plantável neste bloco).
        if (held.is(br.com.closelook.entity.PlacedCassetteEntity.PLACEABLE) && e.getEntity().isShiftKeyDown() && e.getFace() == net.minecraft.core.Direction.UP
                && !(held.getItem() instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof net.minecraft.world.level.block.BushBlock
                && b.getBlock().defaultBlockState().canSurvive(e.getLevel(), pos.above()))) {
            InteractionResult r = br.com.closelook.entity.PlacedCassetteEntity.place(new net.minecraft.world.item.context.UseOnContext(e.getEntity(), e.getHand(), e.getHitVec()));
            if (r != InteractionResult.PASS) {
                e.setCanceled(true);
                e.setCancellationResult(r);
                return;
            }
        }
        if (!Washing.washable(held)) return;
        if (!Washing.washesAt(e.getLevel(), pos) && !Washing.washesAt(e.getLevel(), pos.relative(e.getFace() == null
                ? net.minecraft.core.Direction.UP : e.getFace()))) return;
        if (!e.getLevel().isClientSide) Washing.wash(e.getEntity(), held, pos);
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
    }

    /** Comida em que alguém pôs um produto do laboratório: o efeito vem junto com os dela. */
    @SubscribeEvent
    public static void onEaten(net.minecraftforge.event.entity.living.LivingEntityUseItemEvent.Finish e) {
        if (e.getEntity().level().isClientSide || !br.com.closelook.item.TablewareItem.isFood(e.getItem())) return;
        for (br.com.closelook.world.Drink.Additive a : br.com.closelook.world.Drink.additives(e.getItem()))
            if (e.getEntity() instanceof net.minecraft.world.entity.player.Player p) br.com.closelook.world.Drink.applyEffects(p, a.drink());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        ItemStack held = e.getItemStack();
        if (!Washing.washable(held)) return;
        BlockPos water = Washing.waterInSight(e.getEntity());
        if (water == null) return;
        if (!e.getLevel().isClientSide) Washing.wash(e.getEntity(), held, water);
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
    }
}
