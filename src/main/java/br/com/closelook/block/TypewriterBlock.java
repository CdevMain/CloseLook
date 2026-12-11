package br.com.closelook.block;

import br.com.closelook.core.DocumentService;
import br.com.closelook.core.LabService;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Máquina de escrever antiga. Clique com uma folha (papel ou documento em branco) para colocá-la no rolo;
 * clique vazio para datilografar (abre o editor de sempre, com o som das teclas); agachado e vazio tira a folha.
 */
public class TypewriterBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty PAPER = BooleanProperty.create("paper");
    private static final VoxelShape NS = Block.box(1, 0, 3, 15, 9, 13);
    private static final VoxelShape EW = Block.box(3, 0, 1, 13, 9, 15);

    public TypewriterBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PAPER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, PAPER);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NS : EW;
    }

    /** Aceita uma folha: papel comum ou documento em branco do mod. */
    public static boolean isSheet(ItemStack s) {
        return s.is(Items.PAPER) || (s.is(ModItems.DOCUMENT.get()) && DocumentItem.isBlank(s));
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !(level.getBlockEntity(pos) instanceof TypewriterBlockEntity be)) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        boolean hasSheet = !be.sheet().isEmpty();
        if (level.isClientSide) {
            // Tirar a folha: o sininho e a catraca do carro (só para quem deixou o som ligado).
            if (hasSheet && player.isShiftKeyDown() && held.isEmpty())
                net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                        () -> () -> br.com.closelook.client.document.TypewriterSounds.sheetOut(pos));
            return InteractionResult.SUCCESS;
        }
        ServerPlayer sp = (ServerPlayer) player;
        if (!hasSheet) {
            if (!isSheet(held)) {
                sp.displayClientMessage(Component.translatable("closelook.typewriter.need_sheet"), true);
                return InteractionResult.CONSUME;
            }
            ItemStack one = held.is(Items.PAPER) ? new ItemStack(ModItems.DOCUMENT.get()) : held.copyWithCount(1);
            if (!player.getAbilities().instabuild) held.shrink(1);
            be.setSheet(one);
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 1.2f);
            return InteractionResult.CONSUME;
        }
        if (player.isShiftKeyDown() && held.isEmpty()) {
            ItemStack out = be.sheet();
            be.setSheet(ItemStack.EMPTY);
            if (!player.getInventory().add(out)) player.drop(out, false);
            return InteractionResult.CONSUME;
        }
        type(sp, be);
        return InteractionResult.CONSUME;
    }

    /** Datilografar: a folha em branco vira uma página datilografada do jogador e o editor abre. */
    public static boolean type(ServerPlayer sp, TypewriterBlockEntity be) {
        ItemStack sheet = be.sheet();
        if (sheet.isEmpty()) return false;
        if (DocumentItem.isBlank(sheet)) {
            var actor = br.com.closelook.core.SharingManager.Actor.of(br.com.closelook.core.InvestigationStorage.get(sp.server), sp);
            String title = LabService.portuguese(sp) ? "Página datilografada" : "Typed page";
            var r = br.com.closelook.core.DocumentManager.create(DocumentStorage.get(sp.server), br.com.closelook.core.DocumentManager.maxDocuments(),
                    actor, DocumentType.PRINTED_PAGE, title, null);
            if (!r.ok()) {
                sp.displayClientMessage(Component.translatable(r.status().translationKey()), true);
                return false;
            }
            ItemStack doc = sheet.copyWithCount(1);
            DocumentItem.bind(doc, r.document());
            be.setSheet(doc);
            sheet = doc;
        }
        if (!DocumentItem.isDocument(sheet)) return false;
        Document d = DocumentStorage.get(sp.server).get(DocumentItem.documentId(sheet));
        if (d == null) return false;
        return DocumentService.open(sp, DocContext.typewriter(be.getBlockPos(), d.id()), DocumentView.Mode.OPEN);
    }

    /**
     * Concluir: a folha datilografada sai para o inventário. Página nova: sai a folha e entra outra (papel ou
     * documento em branco do inventário; no criativo não gasta), já aberta no editor.
     * @return o resultado: 0 = nada feito, 1 = folha retirada, 2 = página nova aberta.
     */
    public static int finish(ServerPlayer sp, BlockPos pos, boolean newPage) {
        if (sp.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return 0;
        if (!(sp.level().getBlockEntity(pos) instanceof TypewriterBlockEntity be) || be.sheet().isEmpty()) return 0;
        ItemStack out = be.sheet();
        be.setSheet(ItemStack.EMPTY);
        if (!sp.getInventory().add(out)) sp.drop(out, false);
        if (!newPage) return 1;
        ItemStack fresh = ItemStack.EMPTY;
        if (sp.getAbilities().instabuild) fresh = new ItemStack(ModItems.DOCUMENT.get());
        else {
            var inv = sp.getInventory();
            for (int i = 0; i < inv.getContainerSize() && fresh.isEmpty(); i++) {
                ItemStack s = inv.getItem(i);
                if (!isSheet(s)) continue;
                fresh = s.is(Items.PAPER) ? new ItemStack(ModItems.DOCUMENT.get()) : s.copyWithCount(1);
                s.shrink(1);
            }
        }
        if (fresh.isEmpty()) {
            sp.displayClientMessage(Component.translatable("closelook.typewriter.need_sheet"), true);
            return 1;
        }
        be.setSheet(fresh);
        return type(sp, be) ? 2 : 1;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TypewriterBlockEntity be && !be.sheet().isEmpty())
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, be.sheet());
        super.onRemove(state, level, pos, newState, moving);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TypewriterBlockEntity(pos, state);
    }
}
