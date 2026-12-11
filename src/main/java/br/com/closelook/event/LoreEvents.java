package br.com.closelook.event;

import br.com.closelook.CloseLook;
import br.com.closelook.core.LoreManager;
import br.com.closelook.lore.LoreEvent;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.lore.LoreStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Observa a circulação dos objetos de lore: coleta, transferência, armazenamento, retirada, descarte e
 * destruição, além de uma varredura periódica dos inventários dos jogadores online. Só registra o que o
 * servidor efetivamente viu.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LoreEvents {
    public static final int SCAN_INTERVAL = 100;
    /** Itens no chão cuja saída do mundo já foi explicada (coleta, expiração, explosão). */
    private static final Set<UUID> HANDLED = new HashSet<>();
    /** Objetos de lore no inventário do jogador quando abriu um contêiner. */
    private static final Map<UUID, Set<UUID>> OPEN_SNAPSHOT = new HashMap<>();
    private static int ticks;

    private LoreEvents() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static String dim(Level level) {
        return level.dimension().location().toString();
    }

    private static LoreEvent event(LoreEvent.Kind kind, @Nullable ServerPlayer p, BlockPos pos, Level level, String detail) {
        return new LoreEvent(now(), kind, p == null ? null : p.getUUID(), p == null ? "" : p.getGameProfile().getName(),
                pos.getX(), pos.getY(), pos.getZ(), dim(level), detail);
    }

    @Nullable
    private static LoreObject tracked(MinecraftServer server, ItemStack stack) {
        UUID id = LoreManager.idOf(stack);
        return id == null || server == null ? null : LoreStorage.get(server).get(id);
    }

    @SubscribeEvent
    public static void onPickup(PlayerEvent.ItemPickupEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        LoreObject o = tracked(p.server, event.getStack());
        if (o == null) return;
        HANDLED.add(event.getOriginalEntity().getUUID());
        LoreManager.record(LoreStorage.get(p.server), o, event(LoreManager.pickupKind(o, p.getUUID()), p, p.blockPosition(), p.level(), ""));
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (!(event.getPlayer() instanceof ServerPlayer p)) return;
        LoreObject o = tracked(p.server, event.getEntity().getItem());
        if (o != null) LoreManager.record(LoreStorage.get(p.server), o, event(LoreEvent.Kind.DROP, p, p.blockPosition(), p.level(), ""));
    }

    @SubscribeEvent
    public static void onDeathDrops(LivingDropsEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        for (ItemEntity drop : event.getDrops()) {
            LoreObject o = tracked(p.server, drop.getItem());
            if (o != null) LoreManager.record(LoreStorage.get(p.server), o,
                    event(LoreEvent.Kind.DROP, p, p.blockPosition(), p.level(), "closelook.lore.detail.death"));
        }
    }

    @SubscribeEvent
    public static void onExpire(ItemExpireEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        ItemEntity e = event.getEntity();
        LoreObject o = tracked(e.getServer(), e.getItem());
        if (o == null) return;
        HANDLED.add(e.getUUID());
        LoreManager.record(LoreStorage.get(e.getServer()), o, event(LoreEvent.Kind.DESTROY, null, e.blockPosition(), e.level(),
                "closelook.lore.detail.expired"));
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (event.getLevel().isClientSide) return;
        for (Entity entity : event.getAffectedEntities()) {
            if (!(entity instanceof ItemEntity e)) continue;
            LoreObject o = tracked(e.getServer(), e.getItem());
            if (o == null) continue;
            HANDLED.add(e.getUUID());
            LoreManager.record(LoreStorage.get(e.getServer()), o, event(LoreEvent.Kind.DESTROY, null, e.blockPosition(), e.level(),
                    "closelook.lore.detail.explosion"));
        }
    }

    /** Item sincroniza a configuração de contorno ao aparecer no mundo. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ItemEntity e)) return;
        LoreObject o = tracked(e.getServer(), e.getItem());
        if (o != null && !LoreManager.tagMatches(e.getItem(), o)) {
            ItemStack copy = e.getItem().copy();
            LoreManager.applyTag(copy, o);
            e.setItem(copy);
        }
    }

    /**
     * Item saiu do chão sem coleta/expiração conhecida: lava, fogo e vazio contam como destruição; funil
     * embaixo conta como armazenamento; o resto fica registrado como "sumiu daqui", sem inventar a causa.
     */
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof ItemEntity e)) return;
        if (HANDLED.remove(e.getUUID())) return;
        Entity.RemovalReason reason = e.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        LoreObject o = tracked(e.getServer(), e.getItem());
        if (o == null) return;
        Level level = e.level();
        BlockPos pos = e.blockPosition();
        LoreEvent ev;
        if (e.isInLava()) ev = event(LoreEvent.Kind.DESTROY, null, pos, level, "closelook.lore.detail.lava");
        else if (e.isOnFire()) ev = event(LoreEvent.Kind.DESTROY, null, pos, level, "closelook.lore.detail.fire");
        else if (e.getY() < level.getMinBuildHeight()) ev = event(LoreEvent.Kind.DESTROY, null, pos, level, "closelook.lore.detail.void");
        else {
            BlockPos container = containerNear(level, pos);
            ev = container != null
                    ? event(LoreEvent.Kind.STORE, null, container, level, "closelook.lore.detail.absorbed")
                    : event(LoreEvent.Kind.OBSERVED, null, pos, level, "closelook.lore.detail.vanished");
        }
        LoreManager.record(LoreStorage.get(e.getServer()), o, ev);
    }

    @Nullable
    private static BlockPos containerNear(Level level, BlockPos pos) {
        for (BlockPos p : new BlockPos[]{pos, pos.below()}) {
            BlockEntity be = level.getBlockEntity(p);
            if (br.com.closelook.compat.CompatRegistry.storage(be) != null) return p;
        }
        return null;
    }

    private static Set<UUID> playerLore(ServerPlayer p) {
        Set<UUID> out = new HashSet<>();
        br.com.closelook.compat.CompatRegistry.forEachCarried(p, (stack, live) -> {
            UUID id = LoreManager.idOf(stack);
            if (id != null) out.add(id);
        });
        return out;
    }

    @SubscribeEvent
    public static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (event.getEntity() instanceof ServerPlayer p) OPEN_SNAPSHOT.put(p.getUUID(), playerLore(p));
    }

    @SubscribeEvent
    public static void onContainerClose(PlayerContainerEvent.Close event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Set<UUID> before = OPEN_SNAPSHOT.remove(p.getUUID());
        if (before == null) return;
        Set<UUID> after = playerLore(p);
        AbstractContainerMenu menu = event.getContainer();
        Set<UUID> inContainer = new HashSet<>();
        BlockPos where = null;
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory) continue;
            if (where == null && slot.container instanceof BlockEntity be) where = be.getBlockPos();
            UUID id = LoreManager.idOf(slot.getItem());
            if (id != null) inContainer.add(id);
        }
        if (where == null) where = p.blockPosition();
        String detail = menuName(menu);
        LoreStorage storage = LoreStorage.get(p.server);
        for (UUID id : before) {
            LoreObject o = storage.get(id);
            if (o != null && !after.contains(id) && inContainer.contains(id))
                LoreManager.record(storage, o, event(LoreEvent.Kind.STORE, p, where, p.level(), detail));
        }
        for (UUID id : after) {
            LoreObject o = storage.get(id);
            if (o != null && !before.contains(id))
                LoreManager.record(storage, o, event(LoreEvent.Kind.WITHDRAW, p, where, p.level(), detail));
        }
    }

    private static String menuName(AbstractContainerMenu menu) {
        try {
            ResourceLocation key = BuiltInRegistries.MENU.getKey(menu.getType());
            return key == null ? "" : key.toString();
        } catch (UnsupportedOperationException e) {
            return "";
        }
    }

    /** Varredura periódica dos inventários online: última localização, portador, contorno e duplicatas. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (!br.com.closelook.config.CloseLookConfig.loreTracking()) return;
        if (event.phase != TickEvent.Phase.END || ++ticks < SCAN_INTERVAL) return;
        ticks = 0;
        scan(event.getServer());
    }

    public static void scan(MinecraftServer server) {
        LoreStorage storage = LoreStorage.get(server);
        if (storage.all().isEmpty()) return;
        Map<UUID, List<ServerPlayer>> seen = new LinkedHashMap<>();
        long now = now();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Set<UUID> mine = new HashSet<>();
            br.com.closelook.compat.CompatRegistry.forEachCarried(p, (stack, live) -> {
                UUID id = LoreManager.idOf(stack);
                LoreObject o = id == null ? null : storage.get(id);
                if (o == null) return;
                if (live && !LoreManager.tagMatches(stack, o)) LoreManager.applyTag(stack, o);
                if (mine.add(id)) seen.computeIfAbsent(id, k -> new ArrayList<>()).add(p);
            });
        }
        for (Map.Entry<UUID, List<ServerPlayer>> e : seen.entrySet()) {
            LoreObject o = storage.get(e.getKey());
            ServerPlayer first = e.getValue().get(0);
            LoreManager.sighting(storage, o, first.getUUID(), first.getGameProfile().getName(), first.blockPosition(), dim(first.level()), now);
            if (e.getValue().size() > 1) {
                StringBuilder places = new StringBuilder();
                for (ServerPlayer p : e.getValue()) {
                    if (places.length() > 0) places.append(", ");
                    places.append(p.getGameProfile().getName());
                }
                LoreManager.duplicate(storage, o, first.getUUID(), first.getGameProfile().getName(), first.blockPosition(),
                        dim(first.level()), places.toString(), now);
            }
        }
    }

    /** Depois de editar o contorno: atualiza os itens no chão já carregados. */
    public static void refreshLoaded(MinecraftServer server, LoreObject o) {
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof ItemEntity e && o.id.equals(LoreManager.idOf(e.getItem())) && !LoreManager.tagMatches(e.getItem(), o)) {
                    ItemStack copy = e.getItem().copy();
                    LoreManager.applyTag(copy, o);
                    e.setItem(copy);
                }
            }
        }
        scan(server);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        HANDLED.clear();
        OPEN_SNAPSHOT.clear();
        ticks = 0;
    }
}
