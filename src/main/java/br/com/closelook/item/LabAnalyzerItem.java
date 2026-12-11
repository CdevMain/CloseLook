package br.com.closelook.item;

import br.com.closelook.block.LabAnalyzerBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** Item do analisador: só a administração coloca. */
public class LabAnalyzerItem extends BlockItem {
    public LabAnalyzerItem(Block block, Properties props) {
        super(block, props);
    }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        if (ctx.getPlayer() != null && !LabAnalyzerBlockEntity.admin(ctx.getPlayer())) {
            if (!ctx.getLevel().isClientSide) ctx.getPlayer().displayClientMessage(Component.translatable("closelook.lab.admin_only"), true);
            return InteractionResult.FAIL;
        }
        return super.place(ctx);
    }
}
