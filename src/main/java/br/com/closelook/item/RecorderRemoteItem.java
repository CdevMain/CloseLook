package br.com.closelook.item;

import br.com.closelook.block.RecorderBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Controle remoto do gravador: Shift + clique num gravador colocado vincula; depois, o clique faz o gravador
 * começar a gravar (até o fim da fita) e só quem apertou ouve o aviso sonoro.
 */
public class RecorderRemoteItem extends Item {
    private static final String TAG = "closelook_remote";

    public RecorderRemoteItem(Properties props) {
        super(props);
    }

    @Nullable
    public static GlobalPos linked(ItemStack s) {
        CompoundTag t = s.getTagElement(TAG);
        if (t == null || !t.contains("dim")) return null;
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("dim"));
        if (dim == null) return null;
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(t.getLong("pos")));
    }

    public static void link(ItemStack s, GlobalPos pos) {
        CompoundTag t = s.getOrCreateTagElement(TAG);
        t.putString("dim", pos.dimension().location().toString());
        t.putLong("pos", pos.pos().asLong());
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player p = ctx.getPlayer();
        if (p == null || !p.isShiftKeyDown()) return InteractionResult.PASS;
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof RecorderBlockEntity)) return InteractionResult.PASS;
        if (!ctx.getLevel().isClientSide) {
            link(ctx.getItemInHand(), GlobalPos.of(ctx.getLevel().dimension(), ctx.getClickedPos()));
            p.displayClientMessage(Component.translatable("closelook.remote.linked"), true);
            ctx.getLevel().playSound(null, ctx.getClickedPos(), SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4f, 2f);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide && player instanceof ServerPlayer sp) trigger(sp, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Aciona o gravador vinculado (precisa estar carregado). */
    public static boolean trigger(ServerPlayer p, ItemStack remote) {
        GlobalPos g = linked(remote);
        if (g == null) {
            p.displayClientMessage(Component.translatable("closelook.remote.unlinked"), true);
            return false;
        }
        ServerLevel level = p.server.getLevel(g.dimension());
        if (level == null || !level.isLoaded(g.pos()) || !(level.getBlockEntity(g.pos()) instanceof RecorderBlockEntity be)) {
            p.displayClientMessage(Component.translatable("closelook.remote.out_of_reach"), true);
            p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.6f, 0.6f);
            return false;
        }
        p.getCooldowns().addCooldown(remote.getItem(), 10);
        return be.remoteRecord(p);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        GlobalPos g = linked(stack);
        tooltip.add(g == null ? Component.translatable("closelook.remote.tooltip.unlinked").withStyle(ChatFormatting.GRAY)
                : Component.translatable("closelook.remote.tooltip.linked", g.pos().getX(), g.pos().getY(), g.pos().getZ())
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }
}
