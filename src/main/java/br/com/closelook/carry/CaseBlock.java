package br.com.closelook.carry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;

/**
 * Caixa, bolsa ou maleta no chão. Clique abre; agachado e de mãos vazias, pega (a maleta aberta, antes fecha). A maleta
 * fica em pé ao ser posta (agachado, deitada); em pé não abre: o clique a deita.
 */
public class CaseBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty STANDING = BooleanProperty.create("standing"), OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape BOX_X = box(3.5, 0, 2, 12.5, 8, 14), BOX_Z = box(2, 0, 3.5, 14, 8, 12.5), BAG_X = box(4.5, 0, 1.5, 11.5, 7, 14.5),
            BAG_Z = box(1.5, 0, 4.5, 14.5, 7, 11.5), FLAT_X = box(3.5, 0, 1.5, 12.5, 4, 14.5), FLAT_Z = box(1.5, 0, 3.5, 14.5, 4, 12.5),
            UP_X = box(6, 0, 1.5, 10, 10.5, 14.5), UP_Z = box(1.5, 0, 6, 14.5, 10.5, 10);
    public final Carry.Kind kind;

    public CaseBlock(Carry.Kind kind, Properties props) {
        super(props);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STANDING, false).setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, STANDING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(STANDING, kind.locks && (ctx.getPlayer() == null || !ctx.getPlayer().isShiftKeyDown()));
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        boolean x = s.getValue(FACING).getAxis() == Direction.Axis.X;
        return switch (kind) {
            case BOX -> x ? BOX_X : BOX_Z;
            case BAG -> x ? BAG_X : BAG_Z;
            default -> s.getValue(STANDING) ? x ? UP_X : UP_Z : x ? FLAT_X : FLAT_Z;
        };
    }

    @Override
    public RenderShape getRenderShape(BlockState s) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public boolean isPathfindable(BlockState s, BlockGetter l, BlockPos p, PathComputationType t) {
        return false;
    }

    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof CaseBlockEntity be)) return InteractionResult.PASS;
        boolean open = s.getValue(OPEN);
        if (p.isShiftKeyDown()) {
            if (!p.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
            if (!level.isClientSide) {
                if (kind.locks && open) be.setOpen(false);
                else be.pickUp(p, hand);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (s.getValue(STANDING)) {
            if (!level.isClientSide) {
                level.setBlock(pos, s.setValue(STANDING, false), 3);
                level.playSound(null, pos, kind == Carry.Kind.SECURE ? SoundEvents.METAL_PLACE : SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6f, 0.8f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (kind.locks && !open) {
            if (be.locked()) {
                if (level.isClientSide) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.carry.CodeScreen.open(pos, false));
            } else if (!level.isClientSide) be.setOpen(true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (p instanceof ServerPlayer sp) CaseMenu.open(sp, be);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, @Nullable LivingEntity who, ItemStack from) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CaseBlockEntity be) be.dress(from);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState s, Player p) {
        if (!level.isClientSide && p.isCreative() && level.getBlockEntity(pos) instanceof CaseBlockEntity be && be.plain()) be.taken = true;
        super.playerWillDestroy(level, pos, s, p);
    }

    /** Quebrada ou explodida, cai inteira, com tudo dentro. */
    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof CaseBlockEntity be && !be.taken) {
            be.taken = true;
            popResource(level, pos, be.toItem());
        }
        super.onRemove(s, level, pos, next, moving);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult target, BlockGetter level, BlockPos pos, Player p) {
        ItemStack out = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof CaseBlockEntity be) be.looks(out);
        return out;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new CaseBlockEntity(pos, s);
    }
}
