package br.com.closelook.api;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** O que outro mod pode acrescentar à química do laboratório. Preenchido uma vez, quando o jogo abre. */
public final class LabExtras {
    /** Com {@code base} na outra mão, um extrato puro de {@code effect} vira {@code result} (e não um comprimido). */
    public record Press(Supplier<Item> base, Supplier<MobEffect> effect, Supplier<ItemStack> result) {
    }

    /** Extrato puro que, fervido de novo, vira outro. */
    public static final Map<MobEffect, MobEffect> REBOIL = new HashMap<>();
    /** Efeito que aparece com as cores de outro: a dependência tem as cores do que a causou. */
    public static final Map<MobEffect, MobEffect> SAME_COLORS = new HashMap<>();
    public static final List<Press> PRESSES = new ArrayList<>();
    /** O que há num item que não é comida nem poção (um cigarro, uma garrafa de bebida). */
    public static final List<Function<ItemStack, List<MobEffectInstance>>> CONTENTS = new ArrayList<>();
    /** Rastros no sangue de alguém, além dos efeitos que a pessoa tem. */
    public static final List<Function<LivingEntity, List<MobEffectInstance>>> BLOOD = new ArrayList<>();
    /** Avisado quando alguém toma um extrato, por comprimido, injeção, copo ou comida. */
    public static final List<BiConsumer<Player, List<MobEffectInstance>>> DOSES = new ArrayList<>();

    /** Avisado quando um remédio entra no corpo por frasco, caixinha, xarope ou injeção: quem tomou e o produto. */
    public static final List<BiConsumer<LivingEntity, ItemStack>> TAKEN = new ArrayList<>();

    /** Doença com nome próprio: como ela aparece para quem está olhando este jogo (nulo se o efeito não é doença). */
    public static final List<Function<MobEffect, net.minecraft.network.chat.Component>> DISEASES = new ArrayList<>();

    /** Alguém examinou no microscópio o sangue de {@code patient}, com estes efeitos nele. */
    @FunctionalInterface
    public interface Exam {
        void examined(net.minecraft.server.level.ServerPlayer doctor, String patient, List<MobEffect> found);
    }

    public static final List<Exam> EXAMS = new ArrayList<>();

    /** O nome de um efeito que é doença, ou nulo. */
    @javax.annotation.Nullable
    public static net.minecraft.network.chat.Component disease(MobEffect e) {
        for (var f : DISEASES) {
            var c = f.apply(e);
            if (c != null) return c;
        }
        return null;
    }

    private LabExtras() {
    }
}
