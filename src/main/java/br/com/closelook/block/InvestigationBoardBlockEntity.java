package br.com.closelook.block;

import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Block entity da origem do quadro. Periodicamente reflete na aparência (vazio/parcial/preenchido)
 * a quantidade real de elementos da investigação vinculada.
 */
public class InvestigationBoardBlockEntity extends LinkedInvestigationBlockEntity {
    private static final int REFRESH_TICKS = 40;
    private int tickCounter;

    public InvestigationBoardBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INVESTIGATION_BOARD.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, InvestigationBoardBlockEntity be) {
        if (++be.tickCounter >= REFRESH_TICKS) {
            be.tickCounter = 0;
            be.refreshFill();
        }
    }

    public void refreshFill() {
        if (level == null || level.isClientSide || level.getServer() == null) return;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof InvestigationBoardBlock board)) return;
        Investigation inv = InvestigationStorage.get(level.getServer()).get(investigationId());
        BoardFill fill = BoardFill.of(inv == null ? 0 : inv.elements().size());
        if (state.getValue(InvestigationBoardBlock.FILL) != fill) board.setFill(level, worldPosition, state, fill);
    }
}
