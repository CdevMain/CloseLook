package br.com.closelook.carry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Prateleira de metal: dois andares, cada um com três colunas de duas alturas, para qualquer item, bloco ou caixa. Clique guarda o que está na mão
 * ou pega o que está na mira (agachado, um só).
 */
public class MetalShelfBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final int COLUMNS = 3, LEVELS = 2, FLOORS = 2, SLOTS = COLUMNS * LEVELS * FLOORS;
    /** Altura de uma caixa guardada, em 1/16. */
    public static final float CELL = 3.45f;
    /** Topo de cada chapa, em 1/16: a de cima primeiro. */
    public static final float[] FLOOR = {9, 1};
    private static final VoxelShape NORTH = box(0, 0, 4, 16, 16, 16), SOUTH = box(0, 0, 0, 16, 16, 12), WEST = box(4, 0, 0, 16, 16, 16), EAST = box(0, 0, 0, 12, 16, 16);

    public MetalShelfBlock(Properties props) {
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

    /** A coluna na mira, da esquerda para a direita de quem olha de frente; mais {@link #COLUMNS} × 2 no andar de baixo. */
    static int columnAt(BlockState s, Vec3 v) {
        double x = switch (s.getValue(FACING)) {
            case SOUTH -> v.x;
            case EAST -> -v.z;
            case WEST -> v.z;
            default -> -v.x;
        };
        int col = Math.max(0, Math.min(COLUMNS - 1, (int) Math.floor((x * 16 + 7) / 14 * COLUMNS)));
        return col + (v.y * 16 >= 8 ? 0 : COLUMNS * LEVELS);
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof MetalShelfBlockEntity shelf)) return InteractionResult.PASS;
        if (hit.getDirection() == s.getValue(FACING).getOpposite()) return InteractionResult.PASS;
        ItemStack held = p.getItemInHand(hand);
        // outra prateleira na mão, mirando por cima ou pelo lado: continua a construir
        if (held.is(asItem()) && hit.getDirection() != s.getValue(FACING)) return InteractionResult.PASS;
        int slot = shelf.aimed(hit);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!held.isEmpty()) {
            int put = shelf.put(slot, held);
            if (put == 0) return InteractionResult.CONSUME;
            if (!p.getAbilities().instabuild || held.getItem() instanceof CaseItem) held.shrink(put);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7f, 1f);
        } else {
            if (!CaseItem.handsFree(p, shelf.item(slot))) return InteractionResult.CONSUME;
            ItemStack out = shelf.take(slot, p.isShiftKeyDown() ? 1 : 64);
            if (out.isEmpty()) return InteractionResult.CONSUME;
            p.setItemInHand(hand, out);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7f, 1f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MetalShelfBlockEntity shelf) shelf.dropAll();
        super.onRemove(s, level, pos, next, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new MetalShelfBlockEntity(pos, s);
    }
}
