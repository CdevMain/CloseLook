package br.com.closelook.world;

import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.TablewareItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lavar louça suja (copos, xícaras, taças, pratos, potes e talheres): clicar com ela na água, num caldeirão com água
 * ou em qualquer bloco — de qualquer mod — cujo nome tenha "sink" ou parecidos (pia, lavabo, washbasin, basin...).
 */
public final class Washing {
    /** "sink" em qualquer lugar do nome (kitchen_sink, sinks, sink_cabinet...) ou as palavras pia/lavabo/basin. */
    private static final Pattern SINK = Pattern.compile("sink|(^|_)(pia|pias|lavabo|lavatory|washbasin|wash_basin|basin)(_|$)");

    private Washing() {
    }

    public static boolean isSink(ResourceLocation id) {
        return id != null && SINK.matcher(id.getPath().toLowerCase(Locale.ROOT)).find();
    }

    public static boolean washable(ItemStack s) {
        if (s.getItem() instanceof br.com.closelook.lab.SlideItem) return !br.com.closelook.lab.SlideItem.isEmpty(s) && br.com.closelook.lab.SlideItem.stacked(s).isEmpty();
        if (!Drink.dirty(s)) return false;
        if (s.getItem() instanceof DrinkwareItem || s.getItem() instanceof br.com.closelook.lab.SyringeItem) return true;
        TablewareItem.Kind k = TablewareItem.kind(s);
        return k != null && k.washable();
    }

    /** O bloco lava: pia (pelo nome), caldeirão com água ou água. */
    public static boolean washesAt(Level level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (st.is(Blocks.WATER_CAULDRON) && st.getValue(LayeredCauldronBlock.LEVEL) > 0) return true;
        if (level.getFluidState(pos).is(FluidTags.WATER)) return true;
        return isSink(ForgeRegistries.BLOCKS.getKey(st.getBlock()));
    }

    /** Água que o jogador está olhando (fonte ou corrente), até 5 blocos. */
    public static BlockPos waterInSight(Player p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(5));
        BlockHitResult hit = p.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        return p.level().getFluidState(hit.getBlockPos()).is(FluidTags.WATER) ? hit.getBlockPos() : null;
    }

    /** Limpa a louça (sai o resto e o DNA de quem usou). */
    public static void wash(Player p, ItemStack s, BlockPos at) {
        if (s.getItem() instanceof br.com.closelook.lab.SlideItem) br.com.closelook.lab.SlideItem.clean(s);
        Drink.wash(s);
        ItemStack cutlery = TablewareItem.setPart(s, TablewareItem.SET_CUTLERY);
        if (!cutlery.isEmpty()) {
            Drink.wash(cutlery);
            TablewareItem.setPart(s, TablewareItem.SET_CUTLERY, cutlery);
        }
        Level level = p.level();
        level.playSound(null, at, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 0.5f, 1.4f);
        if (level instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.SPLASH, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 12, 0.25, 0.1, 0.25, 0.1);
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("closelook.tableware.washed", s.getHoverName()), true);
    }
}
