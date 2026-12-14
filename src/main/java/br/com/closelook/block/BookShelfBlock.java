package br.com.closelook.block;

import br.com.closelook.world.ShelfBooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Estante: duas prateleiras de sete lugares, encostada na parede, para livros importados, fichários, livros do Minecraft e
 * os de outros mods ({@link ShelfBooks}). Cada um fica com a lombada para fora; o que está na mira é o que se pega.
 */
public class BookShelfBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final int COLUMNS = 7, ROWS = 2, SLOTS = COLUMNS * ROWS;
    /** Em 1/16, com a frente para o norte: chão das prateleiras (a de cima primeiro), altura do livro e frente da estante. */
    public static final float[] FLOOR = {8.4f, 1f};
    public static final float BOOK = 6.2f, ROW_HEIGHT = 6.6f, FRONT = 8f;

    private static final VoxelShape NORTH = box(0, 0, 8, 16, 16, 16), SOUTH = box(0, 0, 0, 16, 16, 8), WEST = box(8, 0, 0, 16, 16, 16), EAST = box(0, 0, 0, 8, 16, 16);

    public BookShelfBlock(Properties props) {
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
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    // ------------------------------------------------------------------ lugares

    /** Centro do lugar, em 1/16, no eixo x do modelo (o primeiro é o da esquerda de quem olha). */
    public static float slotX(int slot) {
        return 14 - slot % COLUMNS * 2;
    }

    /** Lugar (de largura fixa) sob o ponto clicado, ou -1 (lados, topo e madeira da moldura). */
    public static int slotAt(BlockState state, BlockPos pos, BlockHitResult hit) {
        double[] at = point(state, pos, hit);
        return at == null ? -1 : (int) at[2] * COLUMNS + (int) (at[0] / 2);
    }

    /** Ponto clicado na prateleira: x a partir da parede esquerda e altura do chão dela, em 1/16, e qual prateleira. */
    @Nullable
    static double[] point(BlockState state, BlockPos pos, BlockHitResult hit) {
        Direction f = state.getValue(FACING);
        if (hit.getDirection() != f) return null;
        Vec3 v = hit.getLocation().subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        double x = 8 + 16 * switch (f) {
            case SOUTH -> -v.x;
            case EAST -> v.z;
            case WEST -> -v.z;
            default -> v.x;
        };
        double y = v.y * 16;
        if (x > 15 || x <= 1) return null;
        for (int r = 0; r < ROWS; r++) if (y >= FLOOR[r] && y <= FLOOR[r] + ROW_HEIGHT) return new double[]{15 - x, y - FLOOR[r], r};
        return null;
    }

    /** Caixa de um livro do lugar, em blocos, já virada para o lado da estante (relativa ao canto do bloco). */
    public static AABB slotBox(Direction f, int slot, float thickness, float depth, float pulled) {
        double x0 = (slotX(slot) - thickness / 2) / 16 - 0.5, x1 = (slotX(slot) + thickness / 2) / 16 - 0.5;
        double z0 = (FRONT + 0.6f - pulled) / 16 - 0.5, z1 = z0 + depth / 16;
        double y0 = FLOOR[slot / COLUMNS] / 16, y1 = y0 + BOOK / 16;
        AABB b = switch (f) {
            case SOUTH -> new AABB(-x0, y0, -z0, -x1, y1, -z1);
            case EAST -> new AABB(-z0, y0, x0, -z1, y1, x1);
            case WEST -> new AABB(z0, y0, -x0, z1, y1, -x1);
            default -> new AABB(x0, y0, z0, x1, y1, z1);
        };
        return b.move(0.5, 0, 0.5);
    }

    // ------------------------------------------------------------------ uso

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof BookShelfBlockEntity shelf)) return InteractionResult.PASS;
        if (point(state, pos, hit) == null) return InteractionResult.PASS;
        ItemStack held = p.getItemInHand(hand);
        boolean book = ShelfBooks.accepts(held);
        int slot = shelf.aimed(state, hit, book);
        if (!book && slot < 0) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (book) {
            if (slot < 0 || !shelf.put(slot, held)) {
                p.displayClientMessage(Component.translatable("closelook.shelf.full"), true);
                return InteractionResult.CONSUME;
            }
            if (ShelfBooks.unique(held) || !p.getAbilities().instabuild) held.shrink(1);
            level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_INSERT, SoundSource.BLOCKS, 0.8f, 1f);
        } else {
            ItemStack out = shelf.take(slot);
            if (held.isEmpty()) p.setItemInHand(hand, out);
            else if (!p.getInventory().add(out)) p.drop(out, false);
            level.playSound(null, pos, SoundEvents.CHISELED_BOOKSHELF_PICKUP, SoundSource.BLOCKS, 0.8f, 1f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof BookShelfBlockEntity shelf) shelf.dropAll();
        super.onRemove(state, level, pos, next, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BookShelfBlockEntity(pos, state);
    }
}
