package br.com.closelook.carry;

import br.com.closelook.CloseLook;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Uma caixa ocupa as duas mãos: nada fica na outra. Cheia, também não se bate nem se quebra. Portas e botões continuam funcionando. */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CarryEvents {
    private CarryEvents() {
    }

    /** Há quanto tempo cada pessoa segura uma caixa com algo na outra mão (passar por ela na barra não mexe em nada). */
    private static final java.util.Map<Player, Integer> HOLDING = new java.util.WeakHashMap<>();
    private static final int SETTLE = 6;

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.player.level().isClientSide || !e.player.isAlive()) return;
        twoHands(e.player);
    }

    /** A caixa é sempre levada com as duas mãos, cheia ou vazia. */
    public static void twoHands(Player p) {
        if (p.getOffhandItem().isEmpty()) {
            if (!HOLDING.isEmpty()) HOLDING.remove(p);
            return;
        }
        if (CaseItem.box(p.getOffhandItem())) CaseItem.clearOffhand(p);
        else if (CaseItem.carrying(p)) {
            if (HOLDING.merge(p, 1, Integer::sum) >= SETTLE) {
                CaseItem.clearOffhand(p);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("closelook.case.two_hands.stowed"), true);
            }
        } else HOLDING.remove(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSwap(net.minecraftforge.event.entity.living.LivingSwapItemsEvent.Hands e) {
        if (CaseItem.box(e.getItemSwappedToMainHand()) || CaseItem.box(e.getItemSwappedToOffHand())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHit(PlayerInteractEvent.LeftClickBlock e) {
        if (CaseItem.burdened(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent e) {
        if (CaseItem.burdened(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOffhand(PlayerInteractEvent.RightClickItem e) {
        if (e.getHand() == InteractionHand.OFF_HAND && CaseItem.carrying(e.getEntity())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onOffhandBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() == InteractionHand.OFF_HAND && CaseItem.carrying(e.getEntity())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
        }
    }
}
