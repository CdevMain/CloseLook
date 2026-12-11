package br.com.closelook.block;

import br.com.closelook.entity.ChairSeatEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Cadeira giratória. A base é o modelo do bloco; o assento (com encosto e braços) é desenhado à parte, girado pelo
 * ângulo guardado no bloco. Clique para sentar; sentado, o tronco fica preso ao encosto e Ctrl + mouse para os lados
 * gira a cadeira junto com o jogador.
 */
public class SwivelChairBlock extends BaseEntityBlock {
    public enum Style {
        OFFICE("office_swivel_chair"), WOODEN("wooden_swivel_chair"), LEATHER("leather_swivel_chair");

        public final String id;

        Style(String id) {
            this.id = id;
        }
    }

    /** Altura do assento (em blocos) onde o jogador fica sentado. */
    public static final double SEAT_HEIGHT = 0.56;
    private static final VoxelShape SHAPE = Shapes.or(box(2, 0, 2, 14, 9, 14), box(7, 9, 7, 9, 10, 9));
    public final Style style;

    public SwivelChairBlock(Style style, Properties props) {
        super(props);
        this.style = style;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SwivelChairBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        // De frente para quem colocou.
        if (placer != null && level.getBlockEntity(pos) instanceof SwivelChairBlockEntity be) be.setYaw(placer.getYRot() + 180f);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown() || player.isPassenger()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (ChairSeatEntity.at(level, pos) != null) return InteractionResult.CONSUME; // alguém já está sentado
        if (!(level.getBlockEntity(pos) instanceof SwivelChairBlockEntity be)) return InteractionResult.CONSUME;
        ChairSeatEntity seat = ChairSeatEntity.create(level, pos, be.yaw());
        level.addFreshEntity(seat);
        player.setYRot(be.yaw());
        player.startRiding(seat);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock())) {
            ChairSeatEntity seat = ChairSeatEntity.at(level, pos);
            if (seat != null) {
                seat.ejectPassengers();
                seat.discard();
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
