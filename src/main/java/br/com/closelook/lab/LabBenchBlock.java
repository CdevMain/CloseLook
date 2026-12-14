package br.com.closelook.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** Aparelhos de bancada do laboratório: o microscópio e a centrífuga. */
public class LabBenchBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final VoxelShape MICROSCOPE = Block.box(3, 0, 2, 13, 15, 14), CENTRIFUGE = Block.box(2, 0, 2, 14, 9, 14);
    private final boolean microscope;

    public LabBenchBlock(boolean microscope, Properties props) {
        super(props);
        this.microscope = microscope;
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
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return microscope ? MICROSCOPE : CENTRIFUGE;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        BlockEntity be = level.getBlockEntity(pos);
        if (level.isClientSide) {
            if (be instanceof MicroscopeBlockEntity m && m.opens(p))
                net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                        () -> () -> br.com.closelook.client.lab.MicroscopeScreen.open(m));
            return InteractionResult.SUCCESS;
        }
        if (be instanceof MicroscopeBlockEntity m) m.interact(p, hand);
        if (be instanceof CentrifugeBlockEntity c) c.interact(p, hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())) {
            if (level.getBlockEntity(pos) instanceof MicroscopeBlockEntity m) m.dropContents();
            if (level.getBlockEntity(pos) instanceof CentrifugeBlockEntity c) c.dropContents();
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return microscope ? new MicroscopeBlockEntity(pos, state) : new CentrifugeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return microscope ? null : (l, p, s, be) -> ((CentrifugeBlockEntity) be).tick();
    }
}
