package br.com.closelook.item;

import br.com.closelook.world.Liquids;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Laudo genético do analisador: código de cores de cada líquido e código de letras (DNA) de quem deixou a marca.
 * Os nomes nunca aparecem; identifica quem compara com laudos de referência. Clique exporta o visualizador como
 * fotografia do Close Look (para o quadro ou um fichário de líquidos).
 */
public class LabReportItem extends Item {
    public static final String TAG = "closelook_report";

    public record Report(String code, SampleItem.Source source, List<int[]> colors, String dna, long time) {
    }

    public LabReportItem(Properties props) {
        super(props);
    }

    public static Report fromSample(SampleItem.Data d, long time) {
        List<int[]> colors = new ArrayList<>();
        for (SampleItem.Liquid l : d.liquids()) colors.add(Liquids.colorCode(l.key()));
        return new Report(d.code(), d.source(), colors, Liquids.dna(d.dnaName()), time);
    }

    public static void write(ItemStack stack, Report r) {
        CompoundTag t = stack.getOrCreateTagElement(TAG);
        t.putString("code", r.code());
        t.putString("src", r.source().name());
        ListTag list = new ListTag();
        for (int[] c : r.colors()) list.add(new net.minecraft.nbt.IntArrayTag(c));
        t.put("colors", list);
        t.putString("dna", r.dna());
        t.putLong("time", r.time());
    }

    @Nullable
    public static Report read(ItemStack stack) {
        CompoundTag t = stack.getTagElement(TAG);
        if (t == null) return null;
        SampleItem.Source src;
        try {
            src = SampleItem.Source.valueOf(t.getString("src"));
        } catch (IllegalArgumentException e) {
            src = SampleItem.Source.CUP;
        }
        List<int[]> colors = new ArrayList<>();
        ListTag list = t.getList("colors", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < list.size(); i++) colors.add(list.getIntArray(i));
        return new Report(t.getString("code"), src, colors, t.getString("dna"), t.getLong("time"));
    }

    /** Linha de quadradinhos coloridos (■) do código de um líquido. */
    public static MutableComponent swatches(int[] code) {
        MutableComponent c = Component.empty();
        for (int i : code)
            c.append(Component.literal("■").withStyle(s -> s.withColor(TextColor.fromRgb(Liquids.PALETTE[Math.floorMod(i, Liquids.PALETTE.length)]))));
        return c;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (read(stack) == null) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer sp) br.com.closelook.core.LabService.export(sp, stack);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Report r = read(stack);
        if (r == null) return;
        tooltip.add(Component.literal(r.code()).withStyle(ChatFormatting.GOLD));
        if (r.colors().isEmpty()) tooltip.add(Component.translatable("closelook.report.no_liquid").withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < r.colors().size(); i++)
            tooltip.add(Component.translatable(i == 0 ? "closelook.report.liquid" : "closelook.report.additive").append(" ").append(swatches(r.colors().get(i))));
        tooltip.add(Component.translatable("closelook.report.dna", r.dna().isEmpty() ? "—" : Liquids.dnaPretty(r.dna())).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.closelook.lab_report.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
