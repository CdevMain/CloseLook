package br.com.bobeffects.client;

import br.com.bobeffects.BobEffects;
import br.com.bobeffects.Symptom;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * O que só a pessoa ouve e vê: na alucinação, sons e vultos que não existem (o servidor nem fica sabendo); no pânico, o
 * próprio coração.
 */
@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT)
public final class Phantoms {
    private static final List<SoundEvent> SOUNDS = List.of(SoundEvents.CREEPER_PRIMED, SoundEvents.WOODEN_DOOR_OPEN, SoundEvents.STONE_STEP, SoundEvents.GHAST_AMBIENT,
            SoundEvents.CHEST_OPEN, SoundEvents.VILLAGER_NO, SoundEvents.ENDERMAN_STARE, SoundEvents.PLAYER_HURT, SoundEvents.CAT_AMBIENT);
    private static final List<EntityType<? extends LivingEntity>> FIGURES = List.of(EntityType.VILLAGER, EntityType.ENDERMAN, EntityType.CREEPER, EntityType.SKELETON,
            EntityType.COW, EntityType.ZOMBIE);
    private static final int ID = -0x0B0BE;
    private static int sound = 100, figure = 160, heart;
    private static Entity shown;
    private static int left;

    private Phantoms() {
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null || mc.player == null) {
            shown = null;
            return;
        }
        float seen = Symptom.HALLUCINATION.felt(mc.player), panic = Symptom.PANIC.felt(mc.player);
        if (panic > 0 && --heart <= 0) {
            heart = (int) (16 - 6 * panic);
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, 0.5f + 0.5f * panic, 1.3f);
        }
        if (shown != null && (--left <= 0 || seen <= 0 || shown.level() != mc.level)) {
            if (shown.level() == mc.level) mc.level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
            shown = null;
        }
        if (seen <= 0) return;
        RandomSource r = mc.level.random;
        if (--sound <= 0) {
            sound = (int) ((120 + r.nextInt(240)) / (0.6f + seen));
            double a = r.nextDouble() * Math.PI * 2, d = 4 + r.nextInt(7);
            mc.level.playLocalSound(mc.player.getX() + Math.cos(a) * d, mc.player.getY() + r.nextInt(3), mc.player.getZ() + Math.sin(a) * d,
                    SOUNDS.get(r.nextInt(SOUNDS.size())), SoundSource.AMBIENT, 0.8f, 0.7f + r.nextFloat() * 0.5f, false);
        }
        if (--figure <= 0 && shown == null) {
            figure = (int) ((200 + r.nextInt(300)) / (0.6f + seen));
            show(mc, r);
        }
    }

    /** Um vulto parado no canto da vista, olhando para a pessoa por dois ou três segundos. */
    private static void show(Minecraft mc, RandomSource r) {
        double a = Math.toRadians(mc.player.getYRot() + 90 + (r.nextBoolean() ? 1 : -1) * (15 + r.nextInt(25))), d = 8 + r.nextInt(6);
        double x = mc.player.getX() + Math.cos(a) * d, z = mc.player.getZ() + Math.sin(a) * d;
        BlockPos at = BlockPos.containing(x, mc.player.getY(), z);
        int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
        if (Math.abs(y - mc.player.getY()) > 4) {
            // dentro de casa: no mesmo andar, se houver lugar
            y = at.getY();
            if (!mc.level.getBlockState(at).isAir() || !mc.level.getBlockState(at.above()).isAir() || mc.level.getBlockState(at.below()).isAir()) return;
        }
        LivingEntity f = FIGURES.get(r.nextInt(FIGURES.size())).create(mc.level);
        if (f == null) return;
        float yaw = (float) Math.toDegrees(Mth.atan2(mc.player.getZ() - z, mc.player.getX() - x)) - 90;
        f.setId(ID);
        f.moveTo(x, y, z, yaw, 0);
        f.yBodyRot = f.yBodyRotO = f.yHeadRot = f.yHeadRotO = yaw;
        f.setSilent(true);
        f.noPhysics = true;
        f.setNoGravity(true);
        mc.level.putNonPlayerEntity(ID, f);
        shown = f;
        left = 40 + r.nextInt(30);
    }
}
