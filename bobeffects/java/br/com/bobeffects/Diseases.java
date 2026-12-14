package br.com.bobeffects;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * As doenças do mundo e o que elas fazem em quem está doente. Pegar o efeito por qualquer caminho (comando, sangue de um
 * doente, poção) é pegar a doença inteira: ela dura o que a administração definiu, e não o que a poção dizia.
 */
@Mod.EventBusSubscriber(modid = BobEffects.MODID)
public final class Diseases extends SavedData {
    private static final String KEY = "bobeffects_ill";
    /** Igual no servidor e em cada cliente (que recebe a lista ao entrar). */
    private static final AtomicReferenceArray<Disease> ALL = new AtomicReferenceArray<>(Disease.SLOTS);
    /** A administração curando: passa por cima do "incurável". */
    private static boolean force;

    @Nullable
    public static Disease get(int slot) {
        return ALL.get(slot);
    }

    // ------------------------------------------------------------------ guardar

    private static Diseases store(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(t -> {
            receive(t.getList("all", Tag.TAG_COMPOUND));
            Diseases s = new Diseases();
            s.found = t.getCompound("found");
            return s;
        }, Diseases::new, "bobeffects_diseases");
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.put("all", list());
        t.put("found", found);
        return t;
    }

    /** O que os exames já acharam, por nome de paciente. */
    private CompoundTag found = new CompoundTag();

    static CompoundTag found(MinecraftServer server) {
        return store(server).found;
    }

    static void setFound(MinecraftServer server, String patient, CompoundTag what) {
        Diseases s = store(server);
        if (what.isEmpty()) s.found.remove(patient);
        else s.found.put(patient, what);
        s.setDirty();
    }

    /** Uma entrada por lugar; vazia onde não há doença. */
    public static ListTag list() {
        ListTag l = new ListTag();
        for (int i = 0; i < Disease.SLOTS; i++) l.add(get(i) == null ? new CompoundTag() : get(i).save());
        return l;
    }

    public static void receive(ListTag l) {
        for (int i = 0; i < Disease.SLOTS; i++) ALL.set(i, i < l.size() ? Disease.load(l.getCompound(i)) : null);
    }

    /** Cria, troca ou (nulo) apaga. */
    public static void set(MinecraftServer server, int slot, @Nullable Disease d) {
        Diseases s = store(server);
        ALL.set(slot, d);
        s.setDirty();
        Network.sync(server);
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        store(e.getServer());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        receive(new ListTag());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) {
            Network.sync(p);
            Diagnosis.sync(p);
        }
    }

    // ------------------------------------------------------------------ em cada pessoa

    /** Há quanto tempo (em ticks) a pessoa tem cada doença. Nos jogadores, sobrevive à morte. */
    private static CompoundTag record(LivingEntity who, boolean create) {
        CompoundTag data = who.getPersistentData();
        if (who instanceof Player) {
            if (create && !data.contains(Player.PERSISTED_NBT_TAG)) data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
            data = data.getCompound(Player.PERSISTED_NBT_TAG);
        }
        if (create && !data.contains(KEY)) data.put(KEY, new CompoundTag());
        return data.getCompound(KEY);
    }

    public static MobEffect effect(int slot) {
        return BobEffects.DISEASES.get(slot).get();
    }

    public static boolean infect(LivingEntity who, int slot) {
        Disease d = get(slot);
        if (d == null) return false;
        who.addEffect(new MobEffectInstance(effect(slot), d.span() == Disease.Span.TEMPORARY ? d.minutes() * 1200 : MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
        tick(who);
        return who.hasEffect(effect(slot));
    }

    /** Tira mesmo as incuráveis. */
    public static boolean cure(LivingEntity who, int slot) {
        force = true;
        try {
            return who.removeEffect(effect(slot));
        } finally {
            force = false;
        }
    }

    /** Quanto a doença já avançou, de 0 a 1. */
    public static float progress(LivingEntity who, int slot) {
        Disease d = get(slot);
        return d == null ? 0 : Math.min(1, record(who, false).getInt("d" + slot) / (d.minutes() * 1200f));
    }

    /** Uma vez por segundo em cada doente. */
    public static void tick(LivingEntity who) {
        List<DiseaseEffect> ill = null;
        for (MobEffectInstance i : who.getActiveEffects()) if (i.getEffect() instanceof DiseaseEffect e) {
            if (ill == null) ill = new ArrayList<>(2);
            ill.add(e);
        }
        if (ill == null) return;
        for (DiseaseEffect e : ill) {
            Disease d = get(e.slot);
            if (d == null) {
                cure(who, e.slot);
                continue;
            }
            CompoundTag t = record(who, true);
            String key = "d" + e.slot;
            MobEffectInstance now = who.getEffect(e);
            if (now == null) continue;
            if (!t.contains(key) && (d.span() != Disease.Span.TEMPORARY || now.getDuration() < d.minutes() * 1200 && !now.isInfiniteDuration())
                    || d.span() != Disease.Span.TEMPORARY && !now.isInfiniteDuration())
                who.addEffect(new MobEffectInstance(e, d.span() == Disease.Span.TEMPORARY ? d.minutes() * 1200 : MobEffectInstance.INFINITE_DURATION, now.getAmplifier(), false, false, true));
            int age = Math.min(Integer.MAX_VALUE / 2, t.getInt(key) + 20);
            t.putInt(key, age);
            feel(who, d, progress(who, e.slot), age);
            if (who instanceof Player p) Diagnosis.read(p, e.slot);
        }
    }

    /**
     * Com linha do tempo, cada efeito aparece e some na hora marcada. Sem ela, a progressiva começa só com o primeiro e
     * os outros vão chegando. Nos dois casos, a progressiva fica mais forte. {@code age}: ticks de doença.
     */
    private static void feel(LivingEntity who, Disease d, float progress, int age) {
        int n = d.parts().size();
        boolean timed = d.timed();
        int active = d.progressive() && !timed ? Math.min(n, 1 + (int) (progress * n)) : n;
        int stage = d.progressive() ? Math.min(2, (int) (progress * 3)) : 0;
        for (int k = 0; k < active; k++) {
            MobEffect x = d.parts().get(k).get();
            When when = d.parts().get(k).when();
            if (!Disease.allowed(x) || timed && !d.parts().get(k).at(age) || !when.now(who)) continue;
            int level = Math.min(4, d.parts().get(k).level() + stage);
            MobEffectInstance has = who.getEffect(x);
            // o que depende do clima some logo que ele muda; a visão noturna pisca com menos de 10 segundos sobrando
            int ticks = when == When.ALWAYS || x == net.minecraft.world.effect.MobEffects.NIGHT_VISION ? 320 : 100;
            if (has != null && has.getAmplifier() >= level && (has.isInfiniteDuration() || has.getDuration() > ticks - 80 + (ticks == 100 ? 20 : 0))) continue;
            who.addEffect(new MobEffectInstance(x, ticks, level, true, false, false));
        }
    }

    private static void gone(LivingEntity who, int slot) {
        record(who, false).remove("d" + slot);
        if (who instanceof Player p) Diagnosis.forget(p, slot);
        Disease d = get(slot);
        if (d == null) return;
        for (Disease.Part p : d.parts()) {
            MobEffect x = p.get();
            MobEffectInstance has = x == null ? null : who.getEffect(x);
            // só o que veio da doença: de ambiente e sem ícone
            if (has != null && has.isAmbient() && !has.showIcon()) LATER.add(new Later(who, x));
        }
    }

    /** Tirar um efeito dentro do aviso de outro mexeria na lista que o jogo está percorrendo. */
    private record Later(LivingEntity who, MobEffect effect) {
    }

    private static final List<Later> LATER = new ArrayList<>();

    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent e) {
        if (e.phase != net.minecraftforge.event.TickEvent.Phase.END || LATER.isEmpty()) return;
        List<Later> all = List.copyOf(LATER);
        LATER.clear();
        for (Later l : all) {
            MobEffectInstance has = l.who.getEffect(l.effect);
            if (has != null && has.isAmbient() && !has.showIcon()) l.who.removeEffect(l.effect);
        }
    }

    @SubscribeEvent
    public static void onTick(LivingEvent.LivingTickEvent e) {
        LivingEntity who = e.getEntity();
        if (who.tickCount % 20 == 7 && !who.level().isClientSide && who.isAlive() && !who.getActiveEffects().isEmpty()) tick(who);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRemove(MobEffectEvent.Remove e) {
        if (!(e.getEffect() instanceof DiseaseEffect x) || e.getEntity().level().isClientSide) return;
        Disease d = get(x.slot);
        if (!force && d != null && d.span() == Disease.Span.INCURABLE) e.setCanceled(true);
        else if (!e.isCanceled()) gone(e.getEntity(), x.slot);
    }

    @SubscribeEvent
    public static void onExpired(MobEffectEvent.Expired e) {
        if (e.getEffectInstance() != null && e.getEffectInstance().getEffect() instanceof DiseaseEffect x && !e.getEntity().level().isClientSide) gone(e.getEntity(), x.slot);
    }

    /** As fixas continuam depois da morte; as passageiras morrem junto (mas não na volta do End). */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        CompoundTag t = record(e.getEntity(), false);
        for (int i = 0; i < Disease.SLOTS; i++) {
            if (!t.contains("d" + i)) continue;
            Disease d = get(i);
            if (d == null || d.span() == Disease.Span.TEMPORARY && !e.isEndConquered()) {
                t.remove("d" + i);
                Diagnosis.forget(e.getEntity(), i);
            }
            else {
                int left = d.minutes() * 1200 - t.getInt("d" + i);
                if (d.span() != Disease.Span.TEMPORARY || left > 0)
                    e.getEntity().addEffect(new MobEffectInstance(effect(i), d.span() == Disease.Span.TEMPORARY ? left : MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
            }
        }
    }

    @SubscribeEvent
    public static void onConsumed(LivingEntityUseItemEvent.Finish e) {
        if (!e.getEntity().level().isClientSide) consumed(e.getEntity(), e.getItem());
    }

    /** Comeu ou bebeu isto: se for a cura de alguma coisa que tem, sara. */
    public static void consumed(LivingEntity who, ItemStack s) {
        for (int i = 0; i < Disease.SLOTS; i++) {
            Disease d = get(i);
            if (d == null || !who.hasEffect(effect(i)) || !d.curedBy(s)) continue;
            boolean named = who instanceof Player p && Diagnosis.told(p, i);
            if (!who.removeEffect(effect(i))) continue;
            if (who instanceof Player p) p.displayClientMessage((named ? net.minecraft.network.chat.Component.translatable("bobeffects.disease.cured", d.name())
                    : net.minecraft.network.chat.Component.translatable("bobeffects.disease.cured.unknown"))
                    .withStyle(net.minecraft.ChatFormatting.GREEN), true);
        }
    }
}
