package br.com.bobeffects.client;

import br.com.bobeffects.BobEffects;
import br.com.bobeffects.Diagnosis;
import br.com.bobeffects.Disease;
import br.com.bobeffects.DiseaseEffect;
import br.com.bobeffects.Diseases;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashSet;
import java.util.Set;

/** Quem já estudou a doença no microscópio a reconhece num frasco, num antídoto ou numa seringa. */
@Mod.EventBusSubscriber(modid = BobEffects.MODID, value = Dist.CLIENT)
public final class DiseaseTooltip {
    private DiseaseTooltip() {
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        if (!e.getItemStack().hasTag()) return;
        ItemStack s = Disease.core(e.getItemStack());
        if (!s.hasTag()) return;
        Set<Integer> slots = new LinkedHashSet<>();
        for (MobEffectInstance i : PotionUtils.getCustomEffects(s)) if (i.getEffect() instanceof DiseaseEffect x) slots.add(x.slot);
        ListTag cures = s.getTag().getList("closelook_cures", Tag.TAG_STRING);
        for (int i = 0; i < cures.size(); i++) {
            var id = net.minecraft.resources.ResourceLocation.tryParse(cures.getString(i));
            MobEffect x = id == null ? null : net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getValue(id);
            if (x instanceof DiseaseEffect d) slots.add(d.slot);
        }
        for (int slot : slots) {
            Disease d = Diseases.get(slot);
            // com o próprio diagnóstico, o nome já está no item
            if (d != null && Diagnosis.recognized(slot) && !Diagnosis.shown(slot)) e.getToolTip().add(Component.translatable("bobeffects.disease.recognized", d.name()).withStyle(ChatFormatting.GOLD));
        }
    }
}
