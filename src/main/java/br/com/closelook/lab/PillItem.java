package br.com.closelook.lab;

import br.com.closelook.entity.PlacedCassetteEntity;
import br.com.closelook.world.Drink;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** Comprimido: engole-se mesmo sem fome. Por fora não diz o que é; só quem fez sabe (dá para renomear na bigorna). */
public class PillItem extends Item {
    public PillItem(Properties props) {
        super(props);
    }

    private static final String DYE = "closelook_dye";

    /** A cor do corante posto na prensa; -1 sem corante (a metade colorida mostra a cor do produto). */
    public static int dye(ItemStack s) {
        return s.getTag() != null && s.getTag().contains(DYE) ? s.getTag().getInt(DYE) : -1;
    }

    public static void setDye(ItemStack s, int rgb) {
        s.getOrCreateTag().putInt(DYE, rgb);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(p.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack s) {
        return 16;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.EAT;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack s, Level level, LivingEntity who) {
        if (!level.isClientSide) Chemistry.apply(who, Drink.contents(s));
        if (!(who instanceof Player p) || !p.getAbilities().instabuild) s.shrink(1);
        return s;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        return PlacedCassetteEntity.place(ctx);
    }

    @Override
    public void appendHoverText(ItemStack s, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (level != null && level.isClientSide && br.com.closelook.client.lab.LabTooltips.madeByMe(s))
            tooltip.add(Component.translatable("closelook.chem.you_put", Drink.contents(s).getHoverName()).withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.translatable("item.closelook.pill.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
