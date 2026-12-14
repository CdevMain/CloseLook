package br.com.closelook.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Charuto: segurar o botão leva à boca (a mesma pose da corneta) e dá uma tragada, soltando fumaça; depois de
 * {@link #PUFFS} tragadas vira a bituca, que vai para o cinzeiro. Aceso (já tragado), solta um fiozinho de fumaça na mão.
 */
public class CigarItem extends Item {
    public static final String TAG = "closelook_puffs";
    public static final int PUFFS = 8;
    public final boolean butt;

    public CigarItem(boolean butt, Properties props) {
        super(props);
        this.butt = butt;
    }

    public static int puffs(ItemStack s) {
        return s.getTag() == null ? 0 : s.getTag().getInt(TAG);
    }

    public static boolean lit(ItemStack s) {
        return s.getItem() instanceof CigarItem c && !c.butt && puffs(s) > 0;
    }

    // O que muda num parente do charuto (o cigarro do Bob Effects): tragadas, bituca, modelo deitado, texto e efeito.

    protected int total() {
        return PUFFS;
    }

    protected ItemStack finished() {
        return new ItemStack(br.com.closelook.registry.ModItems.CIGAR_BUTT.get());
    }

    /** Modelo deitado (na mesa, no cinzeiro). */
    public net.minecraft.resources.ResourceLocation lying(ItemStack s) {
        return br.com.closelook.CloseLook.id(butt ? "block/cigar_butt_lying" : "block/cigar_lying");
    }

    /** Chave da mensagem de quando acaba. */
    protected String finishedText() {
        return "closelook.cigar.finished";
    }

    /** Chamado no servidor a cada tragada. */
    protected void puffed(Player p) {
    }

    /** Aceso não empilha com os novos. */
    @Override
    public int getMaxStackSize(ItemStack stack) {
        return butt ? 64 : puffs(stack) > 0 ? 1 : 16;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (butt) return InteractionResultHolder.pass(s);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        // enquanto traga, a ponta (à frente da boca) solta um fiozinho
        if (level.isClientSide && remaining % 4 == 0) {
            Vec3 m = mouth(user).add(user.getLookAngle().scale(0.28));
            level.addParticle(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(), m.x, m.y, m.z, 0, 0.004, 0);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (butt || !(user instanceof Player p)) return stack;
        if (level instanceof ServerLevel sl) {
            Vec3 m = mouth(p), look = p.getLookAngle();
            // a baforada: fumaça saindo da boca, para a frente
            for (int i = 0; i < 9; i++) {
                double f = 0.1 + i * 0.04;
                sl.sendParticles(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(), m.x + look.x * f, m.y + look.y * f, m.z + look.z * f,
                        1, 0.015, 0.01, 0.015, 0.0);
            }
            level.playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.15f, 1.8f);
            puffed(p);
        }
        p.getCooldowns().addCooldown(this, 20);
        ItemStack one = stack.getCount() > 1 ? stack.split(1) : stack;
        int n = puffs(one) + 1;
        ItemStack result;
        if (n >= total()) {
            result = finished();
            if (!level.isClientSide) p.displayClientMessage(Component.translatable(finishedText()), true);
        } else {
            one.getOrCreateTag().putInt(TAG, n);
            result = one;
        }
        if (one == stack) return result;
        if (!p.getInventory().add(result)) p.drop(result, false);
        return stack;
    }

    /** Fumaça na mão enquanto o charuto aceso está segurado. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide || !lit(stack) || !(entity instanceof LivingEntity le)) return;
        boolean held = selected || le.getOffhandItem() == stack;
        if (!held || level.random.nextInt(5) != 0) return;
        Vec3 look = le.getLookAngle(), side = new Vec3(-look.z, 0, look.x).normalize();
        boolean off = le.getOffhandItem() == stack;
        Vec3 p = le.position().add(0, le.getBbHeight() * 0.62, 0).add(look.scale(0.45)).add(side.scale(off ? -0.35 : 0.35));
        level.addParticle(br.com.closelook.registry.ModParticles.CIGAR_SMOKE.get(), p.x, p.y, p.z, 0, 0.004, 0);
    }

    /** Na mão em primeira pessoa: modelo 3D que vai até a boca ao tragar. */
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(br.com.closelook.client.CigarHand.INSTANCE);
    }

    private static Vec3 mouth(LivingEntity e) {
        Vec3 look = e.getLookAngle();
        return e.getEyePosition().add(look.scale(0.35)).add(0, -0.12, 0);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return butt ? 0 : 40;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return butt ? UseAnim.NONE : UseAnim.TOOT_HORN;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (!butt && puffs(stack) > 0)
            tooltip.add(Component.translatable("closelook.cigar.left", total() - puffs(stack)).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
