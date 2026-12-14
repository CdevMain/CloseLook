package br.com.bobeffects;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeHooks;

/** Erva-da-névoa: nasce em grama ou terra, cresce em quatro estágios e se corta sem arrancar, como as frutinhas doces. */
public class MistBushBlock extends BushBlock implements BonemealableBlock {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    private static final VoxelShape[] SHAPES = {box(5, 0, 5, 11, 6, 11), box(3, 0, 3, 13, 10, 13), box(2, 0, 2, 14, 14, 14), box(1, 0, 1, 15, 16, 15)};

    public MistBushBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(AGE);
    }

    @Override
    public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return SHAPES[s.getValue(AGE)];
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState s) {
        return new ItemStack(BobEffects.MISTLEAF.get());
    }

    @Override
    public boolean isRandomlyTicking(BlockState s) {
        return s.getValue(AGE) < 3;
    }

    @Override
    public void randomTick(BlockState s, ServerLevel level, BlockPos pos, RandomSource r) {
        if (s.getValue(AGE) < 3 && level.getRawBrightness(pos.above(), 0) >= 9 && ForgeHooks.onCropsGrowPre(level, pos, s, r.nextInt(5) == 0)) {
            level.setBlock(pos, s.setValue(AGE, s.getValue(AGE) + 1), 2);
            ForgeHooks.onCropsGrowPost(level, pos, s);
        }
    }

    /** Quantas folhas um corte dá em cada estágio: nenhuma, nenhuma, uma, duas ou três. */
    @Override
    public InteractionResult use(BlockState s, Level level, BlockPos pos, Player p, InteractionHand hand, BlockHitResult hit) {
        int age = s.getValue(AGE);
        if (age < 3 && p.getItemInHand(hand).is(Items.BONE_MEAL)) return InteractionResult.PASS;
        if (age < 2) return super.use(s, level, pos, p, hand, hit);
        if (!level.isClientSide) {
            popResource(level, pos, new ItemStack(BobEffects.MISTLEAF.get(), age == 3 ? 2 + level.random.nextInt(2) : 1));
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1f, 0.8f + level.random.nextFloat() * 0.3f);
            level.setBlock(pos, s.setValue(AGE, 1), 2);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState s, boolean client) {
        return s.getValue(AGE) < 3;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource r, BlockPos pos, BlockState s) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource r, BlockPos pos, BlockState s) {
        level.setBlock(pos, s.setValue(AGE, Math.min(3, s.getValue(AGE) + 1)), 2);
    }
}
