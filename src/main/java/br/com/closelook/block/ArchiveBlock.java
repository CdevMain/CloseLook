package br.com.closelook.block;

import br.com.closelook.core.ArchiveService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Arquivo: armário de gavetas que aceita exclusivamente pastas de arquivo do Close Look. Não é um
 * baú: a interface mostra as pastas e, para quem tem acesso, o conteúdo organizado de cada uma.
 * <p>
 * Empilhável: blocos do mesmo Arquivo, um em cima do outro, formam um móvel só, com
 * {@value #SLOTS_PER_BLOCK} espaços por bloco. As pastas da pilha ficam no bloco de baixo (a raiz).
 */
public class ArchiveBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0.5, 1, 0.8, 15.5, 16, 15.5), Block.box(1.5, 0, 2, 14.5, 1, 14.5));
    private static final VoxelShape STACKED = Block.box(0.5, 0, 0.8, 15.5, 16, 15.5);
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<ArchiveSegment> SEGMENT =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("segment", ArchiveSegment.class);
    public static final int SLOTS_PER_BLOCK = 15;
    /** Limite de altura da pilha (evita varreduras longas). */
    public static final int MAX_HEIGHT = 16;

    public ArchiveBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SEGMENT, ArchiveSegment.SINGLE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, SEGMENT);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState below = level.getBlockState(pos.below()), above = level.getBlockState(pos.above());
        boolean b = below.is(this), a = above.is(this);
        if ((b ? height(level, root(level, pos.below())) : 0) + 1 + (a ? height(level, pos.above()) : 0) > MAX_HEIGHT) return null;
        // Empilhado, segue a frente do bloco de baixo (ou de cima) para formar um móvel só.
        Direction facing = b ? below.getValue(FACING) : a ? above.getValue(FACING) : ctx.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing).setValue(SEGMENT, ArchiveSegment.of(b, a));
    }

    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, net.minecraft.world.level.LevelAccessor level,
                                  BlockPos pos, BlockPos neighborPos) {
        if (dir.getAxis() == Direction.Axis.Y)
            return state.setValue(SEGMENT, ArchiveSegment.of(level.getBlockState(pos.below()).is(this), level.getBlockState(pos.above()).is(this)));
        return super.updateShape(state, dir, neighbor, level, pos, neighborPos);
    }

    /** Bloco de baixo da pilha, que guarda as pastas. */
    public static BlockPos root(BlockGetter level, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        BlockPos p = pos;
        for (int i = 0; i < MAX_HEIGHT * 2 && level.getBlockState(p.below()).is(block); i++) p = p.below();
        return p;
    }

    /** Quantos blocos a pilha tem, contando da raiz para cima. */
    public static int height(BlockGetter level, BlockPos root) {
        Block block = level.getBlockState(root).getBlock();
        if (!(block instanceof ArchiveBlock)) return 0;
        int h = 1;
        while (h < MAX_HEIGHT * 2 && level.getBlockState(root.above(h)).is(block)) h++;
        return h;
    }

    public static int capacity(BlockGetter level, BlockPos root) {
        return SLOTS_PER_BLOCK * height(level, root);
    }

    /** Ao colocar, junta na raiz as pastas que estavam em blocos que deixaram de ser raiz. */
    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level.isClientSide || old.is(this)) return;
        BlockPos root = root(level, pos);
        if (!(level.getBlockEntity(root) instanceof ArchiveBlockEntity rootBe)) return;
        int h = height(level, root);
        for (int i = 1; i < h; i++) {
            if (level.getBlockEntity(root.above(i)) instanceof ArchiveBlockEntity be && !be.folders().isEmpty()) {
                for (java.util.UUID id : new java.util.ArrayList<>(be.folders())) {
                    be.remove(id);
                    rootBe.add(id);
                }
            }
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp) {
            // Pasta na mão: guarda direto. Qualquer outro item é recusado (o Arquivo não é um baú).
            if (!ArchiveService.insertFromHand(sp, pos, hand)) ArchiveService.openArchive(sp, pos);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof ArchiveBlockEntity be)
            ArchiveService.splitStack(sl, pos, this, be);
        super.onRemove(state, level, pos, newState, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArchiveBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(SEGMENT) == ArchiveSegment.SINGLE ? SHAPE : STACKED;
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
