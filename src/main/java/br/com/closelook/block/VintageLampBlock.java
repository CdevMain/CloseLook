package br.com.closelook.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Lâmpada vintage (filamento aparente, luz amarela). Pendura no teto como a lanterna ou fica de pé num soquete.
 * Clique acende/apaga; um sinal de redstone que muda também acende (ligado) ou apaga (desligado).
 */
public class VintageLampBlock extends LanternBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape STANDING = Shapes.or(box(6, 0, 6, 10, 2.5, 10), box(5, 2.5, 5, 11, 9, 11));
    private static final VoxelShape HANGING_SHAPE = Shapes.or(box(7.5, 11, 7.5, 8.5, 16, 8.5), box(6.5, 8.5, 6.5, 9.5, 11, 9.5),
            box(5, 1.5, 5, 11, 8.5, 11));

    public VintageLampBlock(Properties props) {
        super(props);
        registerDefaultState(defaultBlockState().setValue(LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LIT);
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = super.getStateForPlacement(ctx);
        return s == null ? null : s.setValue(LIT, true);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(HANGING) ? HANGING_SHAPE : STANDING;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide) toggle(level, pos, state, !state.getValue(LIT));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void toggle(Level level, BlockPos pos, BlockState state, boolean lit) {
        if (state.getValue(LIT) == lit) return;
        level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_ALL);
        level.playSound(null, pos, lit ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.4f, 1.6f);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (level.isClientSide || !level.getBlockState(pos).is(this)) return;
        boolean powered = level.hasNeighborSignal(pos);
        BlockState now = level.getBlockState(pos);
        // Só reage quando o sinal muda (guardado no POWERED implícito: aceso segue o sinal na borda).
        if (powered != now.getValue(LIT) && level.getBlockState(from).isSignalSource() || powered && !now.getValue(LIT))
            toggle(level, pos, now, powered);
    }

    /** Leve brilho quente: de vez em quando um fiapo de calor sobe da lâmpada acesa. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource rnd) {
        if (!state.getValue(LIT) || rnd.nextInt(6) != 0) return;
        double y = pos.getY() + (state.getValue(HANGING) ? 0.55 : 0.6);
        level.addParticle(net.minecraft.core.particles.ParticleTypes.WAX_ON, pos.getX() + 0.5 + (rnd.nextDouble() - 0.5) * 0.2, y,
                pos.getZ() + 0.5 + (rnd.nextDouble() - 0.5) * 0.2, 0, 0.01, 0);
    }
}
