package br.com.closelook.block;

import br.com.closelook.core.InvestigationAccess;
import br.com.closelook.network.AccessContext;
import br.com.closelook.registry.ModBlockEntities;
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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Quadro investigativo multibloco montado na parede. A geometria é genérica (largura x altura
 * de {@link BoardSize}); cada formato concreto define sua propriedade de partes.
 * {@code FACING} é a direção para onde a frente do quadro aponta.
 */
public abstract class InvestigationBoardBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<BoardFill> FILL = EnumProperty.create("fill", BoardFill.class);

    private static final VoxelShape NORTH = Block.box(0, 0, 13, 16, 16, 16);
    private static final VoxelShape SOUTH = Block.box(0, 0, 0, 16, 16, 3);
    private static final VoxelShape EAST = Block.box(0, 0, 0, 3, 16, 16);
    private static final VoxelShape WEST = Block.box(13, 0, 0, 16, 16, 16);

    protected InvestigationBoardBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FILL, BoardFill.EMPTY)
                .setValue(partProperty(), size().origin()));
    }

    public abstract BoardSize size();

    public abstract EnumProperty<BoardPart> partProperty();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, FILL, partProperty());
    }

    /** Direita de quem olha a frente do quadro. */
    public static Direction rightOf(Direction facing) {
        return facing.getCounterClockWise();
    }

    public BlockPos posOf(BlockPos origin, Direction facing, BoardPart part) {
        return origin.relative(rightOf(facing), part.col).above(size().heightOf(part));
    }

    public BlockPos originOf(BlockPos pos, BlockState state) {
        BoardPart part = state.getValue(partProperty());
        return pos.relative(rightOf(state.getValue(FACING)), -part.col).below(size().heightOf(part));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace();
        if (!face.getAxis().isHorizontal()) return null;
        Level level = ctx.getLevel();
        BlockPos origin = ctx.getClickedPos();
        BlockPos wall = origin.relative(face.getOpposite());
        if (!level.getBlockState(wall).isFaceSturdy(level, wall, face)) return null;
        for (BoardPart part : size().parts) {
            BlockPos p = posOf(origin, face, part);
            if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p)) return null;
            if (!level.getBlockState(p).canBeReplaced(ctx)) return null;
        }
        return defaultBlockState().setValue(FACING, face).setValue(partProperty(), size().origin());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        for (BoardPart part : size().parts) {
            if (part == size().origin()) continue;
            level.setBlock(posOf(pos, facing, part), state.setValue(partProperty(), part), Block.UPDATE_ALL);
        }
        if (placer instanceof Player p && level.getBlockEntity(pos) instanceof InvestigationBoardBlockEntity be) {
            be.setBlockOwner(p.getUUID(), p.getGameProfile().getName());
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        Direction facing = state.getValue(FACING);
        BlockPos origin = originOf(pos, state);
        for (BoardPart part : size().parts) {
            if (!posOf(origin, facing, part).equals(neighborPos)) continue;
            boolean valid = neighbor.is(this) && neighbor.getValue(FACING) == facing && neighbor.getValue(partProperty()) == part;
            return valid ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(partProperty()) != size().origin()) {
            BlockPos origin = originOf(pos, state);
            BlockState os = level.getBlockState(origin);
            if (os.is(this) && os.getValue(partProperty()) == size().origin()) {
                level.setBlock(origin, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                level.levelEvent(player, 2001, origin, Block.getId(os));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockPos origin = originOf(pos, state);
        if (player instanceof ServerPlayer sp && level.getBlockEntity(origin) instanceof InvestigationBoardBlockEntity be) {
            AccessContext ctx = new AccessContext(AccessContext.Source.BOARD, origin);
            // Livro ou fotografia de outro mod na mão: anexa ao quadro em vez de abrir a tela.
            if (be.investigationId() != null
                    && br.com.closelook.core.ExternalService.attachFromHand(sp, be.investigationId(), hand, ctx))
                return InteractionResult.CONSUME;
            // Fita cassete na mão: fica presa no quadro (não toca ali; dá para ligar uma transcrição a ela).
            if (be.investigationId() != null
                    && br.com.closelook.core.ExternalService.pinCassette(sp, be.investigationId(), hand))
                return InteractionResult.CONSUME;
            InvestigationAccess.openFromBlock(sp, be, ctx);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        // Quebrar o quadro desfaz o vínculo (a investigação continua existindo).
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof InvestigationBoardBlockEntity be)
            br.com.closelook.core.BlockLinks.removed(level, be);
        super.onRemove(state, level, pos, newState, moving);
    }

    /** Aplica a aparência a todas as partes do quadro. */
    public void setFill(Level level, BlockPos origin, BlockState originState, BoardFill fill) {
        Direction facing = originState.getValue(FACING);
        for (BoardPart part : size().parts) {
            BlockPos p = posOf(origin, facing, part);
            BlockState s = level.getBlockState(p);
            if (s.is(this) && s.getValue(FILL) != fill) level.setBlock(p, s.setValue(FILL, fill), Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(partProperty()) == size().origin() ? new InvestigationBoardBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.INVESTIGATION_BOARD.get()) return null;
        return (lvl, pos, st, be) -> InvestigationBoardBlockEntity.serverTick(lvl, pos, st, (InvestigationBoardBlockEntity) be);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> NORTH;
        };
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
