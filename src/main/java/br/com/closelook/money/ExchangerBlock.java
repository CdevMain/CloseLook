package br.com.closelook.money;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Máquina de troca: dinheiro vira fichas e fichas viram dinheiro, no menor número de peças. Entra por cima ou pelos lados
 * (à mão ou por funil) e sai por baixo (ou à mão). Junta por três segundos desde a última peça; com sinal de redstone, só
 * junta, e troca quando o sinal some.
 */
public class ExchangerBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public ExchangerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof ExchangerBlockEntity be)) return InteractionResult.PASS;
        ItemStack held = p.getItemInHand(hand);
        if (!held.isEmpty() && !Money.piles(held)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (held.isEmpty()) {
            if (!be.collect(p)) p.displayClientMessage(Component.translatable("closelook.exchanger.empty"), true);
        } else if (be.insert(held, false)) {
            if (!p.getAbilities().instabuild) p.setItemInHand(hand, ItemStack.EMPTY);
        } else p.displayClientMessage(Component.translatable(Money.has(held, Money.Mark.TORN) ? "closelook.exchanger.torn" : "closelook.exchanger.refused"), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState s) {
        return true;
    }

    /** Comparador: 15 com a troca pronta, 7 juntando. */
    @Override
    public int getAnalogOutputSignal(BlockState s, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ExchangerBlockEntity be ? be.ready() ? 15 : be.money() + be.chips() > 0 ? 7 : 0 : 0;
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && level.getBlockEntity(pos) instanceof ExchangerBlockEntity be) be.dropAll();
        super.onRemove(s, level, pos, next, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new ExchangerBlockEntity(pos, s);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide || type != Cash.EXCHANGER_BE.get() ? null : (BlockEntityTicker<T>) (BlockEntityTicker<ExchangerBlockEntity>) (l, p, st, be) -> be.tick();
    }
}
