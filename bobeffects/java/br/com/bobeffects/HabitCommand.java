package br.com.bobeffects;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;

/** {@code /bobeffects habit <jogador>}: ver; com a substância e um número de 0 a 100, mudar; {@code cure}: zerar tudo. */
final class HabitCommand {
    private HabitCommand() {
    }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("bobeffects").requires(s -> s.hasPermission(2)).then(Commands.literal("disease").executes(c -> {
            Network.open(c.getSource().getPlayerOrException());
            return 1;
        }).then(Commands.literal("give").then(spread(true))).then(Commands.literal("cure").then(spread(false)))));
        d.register(Commands.literal("bobeffects").requires(s -> s.hasPermission(2)).then(Commands.literal("habit")
                .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    show(c.getSource(), EntityArgument.getPlayer(c, "player"));
                    return 1;
                }).then(Commands.literal("cure").executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    for (Substance s : Substance.values()) Habits.clear(p, s);
                    show(c.getSource(), p);
                    return 1;
                })).then(Commands.argument("substance", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(Substance.values()).map(s -> s.id), b))
                        .then(Commands.argument("level", IntegerArgumentType.integer(0, 100)).executes(c -> {
                            ServerPlayer p = EntityArgument.getPlayer(c, "player");
                            String id = StringArgumentType.getString(c, "substance");
                            for (Substance s : Substance.values()) if (s.id.equals(id)) {
                                if (IntegerArgumentType.getInteger(c, "level") == 0) Habits.clear(p, s);
                                else Habits.set(p, s, IntegerArgumentType.getInteger(c, "level"));
                                show(c.getSource(), p);
                                return 1;
                            }
                            c.getSource().sendFailure(Component.translatable("bobeffects.habit.unknown", id));
                            return 0;
                        }))))));
    }

    /** {@code <alvos> <número da doença>}. */
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, net.minecraft.commands.arguments.selector.EntitySelector> spread(boolean give) {
        return Commands.argument("targets", EntityArgument.entities()).then(Commands.argument("disease", IntegerArgumentType.integer(1, Disease.SLOTS))
                .suggests((c, b) -> {
                    for (int i = 0; i < Disease.SLOTS; i++) if (Diseases.get(i) != null) b.suggest(i + 1, Component.literal(Diseases.get(i).name()));
                    return b.buildFuture();
                }).executes(c -> {
                    int slot = IntegerArgumentType.getInteger(c, "disease") - 1, n = 0;
                    Disease x = Diseases.get(slot);
                    if (x == null) {
                        c.getSource().sendFailure(Component.translatable("bobeffects.disease.none"));
                        return 0;
                    }
                    for (var e : EntityArgument.getEntities(c, "targets"))
                        if (e instanceof net.minecraft.world.entity.LivingEntity l && (give ? Diseases.infect(l, slot) : Diseases.cure(l, slot))) n++;
                    int total = n;
                    c.getSource().sendSuccess(() -> Component.translatable(give ? "bobeffects.disease.given_n" : "bobeffects.disease.removed_n", x.name(), total), true);
                    return n;
                }));
    }

    private static void show(CommandSourceStack to, ServerPlayer p) {
        to.sendSuccess(() -> Component.translatable("bobeffects.habit.of", p.getName()), false);
        for (Substance s : Substance.values())
            to.sendSuccess(() -> Component.translatable(Habits.hooked(p, s) ? "bobeffects.habit.line_hooked" : "bobeffects.habit.line",
                    Component.translatable("bobeffects.substance." + s.id), Math.round(Habits.level(p, s))), false);
    }
}
