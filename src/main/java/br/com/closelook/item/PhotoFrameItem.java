package br.com.closelook.item;

import br.com.closelook.entity.DocumentPileEntity;
import br.com.closelook.entity.PhotoFrameEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.List;

/** Moldura de fotos: a de parede (grade 2x2) vai numa face lateral; o porta-retrato vai em cima de uma superfície. */
public class PhotoFrameItem extends Item {
    private final boolean wall;

    public PhotoFrameItem(boolean wall, Properties props) {
        super(props);
        this.wall = wall;
    }

    public boolean wall() {
        return wall;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        var player = ctx.getPlayer();
        Level level = ctx.getLevel();
        BlockPos clicked = ctx.getClickedPos();
        Direction face = ctx.getClickedFace();
        if (player == null) return InteractionResult.PASS;
        PhotoFrameEntity e;
        if (wall) {
            if (!face.getAxis().isHorizontal()) return InteractionResult.PASS;
            e = PhotoFrameEntity.wall(level, clicked, face, player.getUUID());
        } else {
            if (face != Direction.UP) return InteractionResult.PASS;
            double top = DocumentPileEntity.supportTop(level, clicked);
            if (Double.isNaN(top)) return InteractionResult.PASS;
            var hit = ctx.getClickLocation();
            double x = Math.max(clicked.getX() + 0.25, Math.min(clicked.getX() + 0.75, hit.x));
            double z = Math.max(clicked.getZ() + 0.25, Math.min(clicked.getZ() + 0.75, hit.z));
            // De frente para quem colocou.
            e = PhotoFrameEntity.desk(level, x, top, z, player.getYRot() + 180f, player.getUUID());
        }
        boolean coversPapers = wall && level.getEntitiesOfClass(br.com.closelook.entity.WallDocumentEntity.class, e.getBoundingBox().inflate(2.5),
                w -> w.getDirection() == face && w.quadsWith(null).stream().anyMatch(q -> br.com.closelook.world.WallLayout.overlap(q, e.quad(), face)))
                .size() > 0;
        if (!e.survives() || coversPapers || !level.getEntitiesOfClass(PhotoFrameEntity.class, e.getBoundingBox().deflate(0.05), f -> !f.isRemoved()).isEmpty()
                || (!wall && !level.noCollision(e.getBoundingBox().deflate(0.05)))) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("closelook.world.cannot_place"), true);
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!level.mayInteract(player, clicked)) return InteractionResult.FAIL;
        level.addFreshEntity(e);
        level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PAINTING_PLACE, SoundSource.BLOCKS, 1f, 1.1f);
        if (!player.getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(wall ? "item.closelook.photo_frame_wall.tooltip" : "item.closelook.photo_frame_desk.tooltip")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
