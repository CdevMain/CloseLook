package br.com.closelook.item;

import br.com.closelook.document.StampDesign;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Carimbo. Novo, abre a tela de desenho (botão direito); depois de gerado, o desenho e a identidade ficam
 * fixos. Com um carimbo no inventário, o editor de documentos mostra o ícone para carimbar.
 */
public class StampItem extends Item {
    private final StampDesign.Shape shape;

    public StampItem(Properties props) {
        this(StampDesign.Shape.STAMP, props);
    }

    public StampItem(StampDesign.Shape shape, Properties props) {
        super(props);
        this.shape = shape;
    }

    public StampDesign.Shape shape() {
        return shape;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (StampDesign.of(stack) != null) {
            if (!level.isClientSide)
                player.displayClientMessage(Component.translatable("closelook.stamp.use_in_editor"), true);
            return InteractionResultHolder.success(stack);
        }
        if (level.isClientSide)
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.document.StampDesignScreen.open(hand, shape));
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        StampDesign d = StampDesign.of(stack);
        if (d == null) tooltip.add(Component.translatable("closelook.stamp.blank").withStyle(ChatFormatting.GRAY));
        else tooltip.add(Component.translatable("closelook.stamp.serial", d.serial()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    /** Desenho do carimbo com este UUID no inventário do jogador (validação do servidor), ou null. */
    @Nullable
    public static StampDesign held(ServerPlayer player, @Nullable UUID id) {
        if (id == null) return null;
        for (ItemStack s : br.com.closelook.core.DeskTools.all(player, x -> x.getItem() instanceof StampItem)) {
            StampDesign d = StampDesign.of(s);
            if (d != null && d.id().equals(id)) return d;
        }
        return null;
    }

    /** Agachado, clique em cima de uma mesa: deixa o carimbo ali. */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }
}
