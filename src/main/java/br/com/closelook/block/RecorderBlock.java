package br.com.closelook.block;

import br.com.closelook.audio.Cassette;
import br.com.closelook.item.PortableRecorderItem;
import br.com.closelook.menu.RecorderMenu;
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
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Gravador colocado no chão. Os botões do modelo (rebobinar, tocar, parar e o vermelho de gravar) funcionam olhando
 * para eles; clicar no corpo abre a tela do gravador (fita e etiqueta). A luz pisca enquanto grava.
 */
public class RecorderBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final EnumProperty<RecorderMode> MODE = EnumProperty.create("mode", RecorderMode.class);
    public static final BooleanProperty HAS_TAPE = BooleanProperty.create("has_tape");
    private static final VoxelShape NS = Block.box(3, 0, 4, 13, 6, 12);
    private static final VoxelShape EW = Block.box(4, 0, 3, 12, 6, 13);

    public enum Button {REWIND, PLAY, STOP, RECORD}

    /** Botões no topo, em coordenadas do modelo vistas de frente: u (esquerda→direita) e v (frente→fundo), em 1/16. */
    public static final float BUTTON_V0 = 8.5f, BUTTON_V1 = 11f, TOP = 5f;
    public static final float[][] BUTTON_U = {{3.5f, 5.5f}, {5.75f, 7.75f}, {8f, 10f}, {10.25f, 12.5f}};

    public RecorderBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MODE, RecorderMode.IDLE)
                .setValue(HAS_TAPE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, MODE, HAS_TAPE);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        return canSurvive(s, ctx.getLevel(), ctx.getClickedPos()) ? s : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, net.minecraft.world.level.LevelAccessor level,
                                  BlockPos pos, BlockPos otherPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, other, level, pos, otherPos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : EW;
    }

    /** Converte o ponto clicado para (u, v) do modelo, em 1/16, conforme a direção da frente. */
    public static float[] local(Direction facing, double x, double z) {
        return switch (facing) {
            case SOUTH -> new float[]{(float) (x * 16), (float) ((1 - z) * 16)};
            case EAST -> new float[]{(float) ((1 - z) * 16), (float) ((1 - x) * 16)};
            case WEST -> new float[]{(float) (z * 16), (float) (x * 16)};
            default -> new float[]{(float) ((1 - x) * 16), (float) (z * 16)};
        };
    }

    @Nullable
    public static Button buttonAt(Direction facing, BlockPos pos, Vec3 hit) {
        double y = (hit.y - pos.getY()) * 16;
        if (y < TOP - 0.1) return null;
        float[] uv = local(facing, hit.x - pos.getX(), hit.z - pos.getZ());
        if (uv[1] < BUTTON_V0 - 0.2f || uv[1] > BUTTON_V1 + 0.2f) return null;
        for (int i = 0; i < BUTTON_U.length; i++)
            if (uv[0] >= BUTTON_U[i][0] - 0.15f && uv[0] <= BUTTON_U[i][1] + 0.15f) return Button.values()[i];
        return null;
    }

    public static void press(RecorderBlockEntity be, Button b, @Nullable ServerPlayer p) {
        switch (b) {
            case REWIND -> be.rewind(p);
            case PLAY -> be.play(p);
            case STOP -> be.stop(p);
            case RECORD -> be.record(p);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof RecorderBlockEntity be)) return InteractionResult.PASS;
        Button b = buttonAt(state.getValue(FACING), pos, hit.getLocation());
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer sp = (ServerPlayer) player;
        if (b != null) {
            press(be, b, sp);
            return InteractionResult.CONSUME;
        }
        ItemStack held = player.getItemInHand(hand);
        // Com uma fita na mão e o gravador vazio: insere direto.
        if (Cassette.is(held) && be.tape().isEmpty()) {
            be.insert(held);
            return InteractionResult.CONSUME;
        }
        RecorderMenu.openBlock(sp, be);
        return InteractionResult.CONSUME;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RecorderBlockEntity be) be.redstone(level.getBestNeighborSignal(pos));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof RecorderBlockEntity be && stack.getItem() instanceof PortableRecorderItem item) {
            be.setColor(item.getColor(stack));
            if (!level.isClientSide) {
                BlockState s = level.getBlockState(pos);
                level.setBlock(pos, s.setValue(HAS_TAPE, !be.tape().isEmpty()), 3);
            }
        }
    }

    /** O item volta com a fita dentro e a cor. */
    public static ItemStack drop(RecorderBlockEntity be) {
        ItemStack out = new ItemStack(br.com.closelook.registry.ModItems.PORTABLE_RECORDER.get());
        be.stop(null);
        PortableRecorderItem.setTape(out, be.tape());
        if (be.color() != PortableRecorderItem.DEFAULT_COLOR) ((PortableRecorderItem) out.getItem()).setColor(out, be.color());
        return out;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof RecorderBlockEntity be) {
            net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, drop(be));
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack s = new ItemStack(this);
        if (level.getBlockEntity(pos) instanceof RecorderBlockEntity be && be.color() != PortableRecorderItem.DEFAULT_COLOR
                && s.getItem() instanceof PortableRecorderItem item) item.setColor(s, be.color());
        return s;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return false;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RecorderBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != ModBlockEntities.RECORDER.get() ? null
                : (l, p, s, be) -> RecorderBlockEntity.serverTick(l, p, s, (RecorderBlockEntity) be);
    }
}
