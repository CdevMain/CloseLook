package br.com.closelook.block;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Mesa de investigação (multibloco 2x1). A metade MAIN fica onde o jogador clicou e a SIDE
 * à direita de quem a coloca. Clique direito abre a investigação vinculada após validação no servidor.
 */
public class InvestigationDeskBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<DeskPart> PART = EnumProperty.create("part", DeskPart.class);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 13, 0, 16, 16, 16), Block.box(1, 0, 1, 15, 13, 15));

    public InvestigationDeskBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, DeskPart.MAIN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, PART);
    }

    /** Direção da MAIN para a SIDE: à direita de quem olha a frente da mesa. */
    public static Direction sideDirection(Direction facing) {
        return facing.getCounterClockWise();
    }

    public static BlockPos partnerPos(BlockPos pos, BlockState state) {
        Direction d = sideDirection(state.getValue(FACING));
        return state.getValue(PART) == DeskPart.MAIN ? pos.relative(d) : pos.relative(d.getOpposite());
    }

    public static BlockPos mainPos(BlockPos pos, BlockState state) {
        return state.getValue(PART) == DeskPart.MAIN ? pos : partnerPos(pos, state);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        BlockPos side = ctx.getClickedPos().relative(sideDirection(facing));
        Level level = ctx.getLevel();
        if (!level.getWorldBorder().isWithinBounds(side) || !level.getBlockState(side).canBeReplaced(ctx)) return null;
        return defaultBlockState().setValue(FACING, facing).setValue(PART, DeskPart.MAIN);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        level.setBlock(partnerPos(pos, state), state.setValue(PART, DeskPart.SIDE), Block.UPDATE_ALL);
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof InvestigationDeskBlockEntity be) {
            be.setBlockOwner(p.getUUID(), p.getGameProfile().getName());
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (neighborPos.equals(partnerPos(pos, state))) {
            boolean valid = neighbor.is(this) && neighbor.getValue(FACING) == state.getValue(FACING)
                    && neighbor.getValue(PART) != state.getValue(PART);
            return valid ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) == DeskPart.SIDE) {
            BlockPos main = partnerPos(pos, state);
            BlockState ms = level.getBlockState(main);
            if (ms.is(this) && ms.getValue(PART) == DeskPart.MAIN) {
                level.setBlock(main, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                level.levelEvent(player, 2001, main, Block.getId(ms));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockPos main = mainPos(pos, state);
        if (player instanceof ServerPlayer sp && level.getBlockEntity(main) instanceof InvestigationDeskBlockEntity be) {
            AccessContext ctx = new AccessContext(AccessContext.Source.DESK, main);
            // Livro ou fotografia de outro mod na mão: anexa à investigação da mesa.
            if (be.investigationId() != null
                    && br.com.closelook.core.ExternalService.attachFromHand(sp, be.investigationId(), hand, ctx))
                return InteractionResult.CONSUME;
            if (isDrawerHit(pos, hit)) be.openDrawers(sp);
            else InvestigationAccess.openFromBlock(sp, be, ctx);
        }
        return InteractionResult.CONSUME;
    }

    /** Clique abaixo do tampo (no gaveteiro ou nas laterais) abre as gavetas; no tampo abre o editor. */
    public static boolean isDrawerHit(BlockPos pos, BlockHitResult hit) {
        if (hit.getDirection() == Direction.UP || hit.getDirection() == Direction.DOWN) return false;
        return hit.getLocation().y - pos.getY() < TOP_Y / 16.0;
    }

    public static final double TOP_Y = 13;

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof InvestigationDeskBlockEntity be) {
            be.dropDrawers();
            br.com.closelook.core.BlockLinks.removed(level, be);
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == DeskPart.MAIN ? new InvestigationDeskBlockEntity(pos, state) : null;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
