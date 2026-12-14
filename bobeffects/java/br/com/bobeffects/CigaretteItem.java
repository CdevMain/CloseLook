package br.com.bobeffects;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Cigarro de folha-da-névoa: quatro tragadas, cada uma acalma um pouco e conta para o costume; sobra a bituca. Com o
 * Close Look instalado quem vale é o {@link JointItem}, que também vai para a mesa e para o cinzeiro.
 */
public class CigaretteItem extends Item {
    public static final int PUFFS = 4;
    /** O mesmo nome do charuto do Close Look: pôr ou tirar aquele mod não apaga um cigarro aceso. */
    private static final String TAG = "closelook_puffs";

    public CigaretteItem(Properties props) {
        super(props);
    }

    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(br.com.bobeffects.client.CigaretteHand.INSTANCE);
    }

    public static int puffs(ItemStack s) {
        return s.getTag() == null ? 0 : s.getTag().getInt(TAG);
    }

    @Override
    public int getMaxStackSize(ItemStack s) {
        return puffs(s) > 0 ? 1 : 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(p.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return 32;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.TOOT_HORN;
    }

    /** A fumaça do charuto do Close Look, se ele estiver instalado. */
    private static ParticleOptions smoke() {
        return ForgeRegistries.PARTICLE_TYPES.getValue(new ResourceLocation("closelook", "cigar_smoke")) instanceof ParticleOptions o ? o : ParticleTypes.SMOKE;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
        if (!(who instanceof Player p)) return stack;
        if (level instanceof ServerLevel l) {
            Vec3 look = p.getLookAngle(), m = p.getEyePosition().add(look.scale(0.35)).add(0, -0.12, 0);
            for (int i = 0; i < 8; i++) l.sendParticles(smoke(), m.x + look.x * i * 0.05, m.y + look.y * i * 0.05, m.z + look.z * i * 0.05, 1, 0.015, 0.01, 0.015, 0);
            l.playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.12f, 1.9f);
            puffed(p);
        }
        p.getCooldowns().addCooldown(this, 15);
        ItemStack one = stack.getCount() > 1 ? stack.split(1) : stack;
        int n = puffs(one) + 1;
        if (n >= PUFFS) one = new ItemStack(BobEffects.CIGARETTE_BUTT.get());
        else one.getOrCreateTag().putInt(TAG, n);
        if (stack.isEmpty() || n > 1) return one;
        if (one != stack && !p.getInventory().add(one)) p.drop(one, false);
        return stack;
    }

    /** O que uma tragada faz: acalma (as tragadas se somam até três minutos) e conta para o costume. */
    static void puffed(Player p) {
        MobEffectInstance now = p.getEffect(BobEffects.EFFECTS.get(Symptom.CALM).get());
        if (now == null || !now.isInfiniteDuration())
            p.addEffect(new MobEffectInstance(BobEffects.EFFECTS.get(Symptom.CALM).get(), Math.min(20 * 180, (now == null ? 0 : now.getDuration()) + 20 * 30), 0, false, false, true));
        Habits.use(p, Substance.LEAF, 3);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> out, TooltipFlag flag) {
        if (puffs(s) > 0) out.add(Component.translatable("item.bobeffects.cigarette.left", PUFFS - puffs(s)).withStyle(ChatFormatting.GOLD));
        out.add(Component.translatable("item.bobeffects.cigarette.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
