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
        if (!Washing.washable(held)) return;
        BlockPos pos = e.getPos();
        if (!Washing.washesAt(e.getLevel(), pos) && !Washing.washesAt(e.getLevel(), pos.relative(e.getFace() == null
                ? net.minecraft.core.Direction.UP : e.getFace()))) return;
        if (!e.getLevel().isClientSide) Washing.wash(e.getEntity(), held, pos);
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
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
