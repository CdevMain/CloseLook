package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;

/** Guia médico: química, remédios, seringa, sangue, doenças e vírus, ilustrado. Lê-se na mão ou deixado na mesa. */
public class MedicalGuideItem extends Item {
    public MedicalGuideItem(Properties props) {
        super(props);
    }

    /** Abre na tela de quem chamou (só no cliente). */
    public static void read(Level level) {
        if (level.isClientSide) DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> br.com.closelook.client.lab.MedicalGuideScreen.open(null, ""));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        read(level);
        return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.closelook.medical_guide.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
