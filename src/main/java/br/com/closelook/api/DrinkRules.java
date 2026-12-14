package br.com.closelook.api;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * O que cada bebida faz em quem bebe. Quem cuida disso é um mod de efeitos (o Bob Effects): ele põe aqui a sua versão, o
 * Close Look avisa a cada dose bebida e mostra as regras no painel da administração. Sem ele, beber não faz nada.
 */
public interface DrinkRules {
    /** {@code chance} de 0 a 100; {@code strength} de 1 a 3; {@code extra}: o que vem junto ("" para nada). */
    record Rule(int chance, int strength, String extra) {
    }

    /** Os nomes técnicos de todas as bebidas que dá para configurar, as que embebedam primeiro. */
    List<String> drinks(MinecraftServer server);

    Rule rule(MinecraftServer server, String drink);

    /** Regra nula: volta ao que vem com o mod. */
    void set(MinecraftServer server, String drink, @Nullable Rule rule);

    /** O que pode vir junto com a bebedeira, começando por "" (nada). */
    List<String> extras();

    Component extraName(String extra);

    /** Uma dose bebida. Só no servidor. */
    void drank(Player p, ItemStack drink);

    /** Abre a tela das doenças (Bob Effects). */
    default void openDiseases(net.minecraft.server.level.ServerPlayer p) {
    }

    /** A versão em uso; um vetor de um lugar porque interfaces não têm campo que mude. */
    DrinkRules[] ACTIVE = new DrinkRules[1];

    @Nullable
    static DrinkRules active() {
        return ACTIVE[0];
    }

    static void notifyDrank(Player p, ItemStack drink) {
        DrinkRules r = ACTIVE[0];
        if (r != null && !p.level().isClientSide) r.drank(p, drink);
    }
}
