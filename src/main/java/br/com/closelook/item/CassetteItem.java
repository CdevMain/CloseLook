package br.com.closelook.item;

import br.com.closelook.audio.Cassette;
import br.com.closelook.audio.CassetteTier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Fita cassete (normal 5 min, estendida 10 min, grande 20 min). Tingível com corantes (a carcaça muda de cor; o
 * rolo mostra o tipo). Só toca dentro de um gravador colocado; cópias são feitas na copiadora de fitas.
 */
public class CassetteItem extends Item implements DyeableLeatherItem {
    public static final int DEFAULT_COLOR = 0x2B2B2E;
    private final CassetteTier tier;

    public CassetteItem(CassetteTier tier, Properties props) {
        super(props);
        this.tier = tier;
    }

    public CassetteTier tier() {
        return tier;
    }

    /** Agachar + clicar na face de cima de uma superfície: deita a fita ali. */
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
        return br.com.closelook.entity.PlacedCassetteEntity.place(ctx);
    }

    @Override
    public int getColor(ItemStack stack) {
        var display = stack.getTagElement("display");
        return display != null && display.contains("color", 99) ? display.getInt("color") : DEFAULT_COLOR;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String label = Cassette.label(stack);
        if (!label.isEmpty()) tooltip.add(Component.literal("\u201C" + label + "\u201D").withStyle(ChatFormatting.WHITE));
        if (!Cassette.blank(stack)) {
            boolean copy = Cassette.isCopy(stack), rewind = Cassette.needsRewind(stack);
            tooltip.add(Component.translatable(copy ? "closelook.cassette.copy" : "closelook.cassette.original")
                    .withStyle(copy ? ChatFormatting.AQUA : ChatFormatting.GOLD));
            tooltip.add(Component.translatable(rewind ? "closelook.cassette.needs_rewind" : "closelook.cassette.rewound")
                    .withStyle(rewind ? ChatFormatting.RED : ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("closelook.cassette.time", CassetteTier.clock(Cassette.length(stack)),
                CassetteTier.clock(tier.capacityMs)).withStyle(ChatFormatting.GRAY));
        if (Cassette.blank(stack)) tooltip.add(Component.translatable("closelook.cassette.blank").withStyle(ChatFormatting.DARK_GRAY));
        else if (Cassette.full(stack)) tooltip.add(Component.translatable("closelook.cassette.full").withStyle(ChatFormatting.DARK_GRAY));
    }
}
