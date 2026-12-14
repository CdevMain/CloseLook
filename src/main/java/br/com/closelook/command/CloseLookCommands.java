package br.com.closelook.command;

import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingService;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;

import java.util.Collection;

/**
 * Comandos do Close Look:
 * <ul>
 *     <li>/closelook invites — abre os convites pendentes do próprio jogador (todos)</li>
 *     <li>Restritos à DM:</li>
 *     <li>/closelook limit &lt;jogador&gt; &lt;n&gt; — limite individual de investigações</li>
 *     <li>/closelook limit &lt;jogador&gt; reset — volta ao limite padrão do servidor</li>
 *     <li>/closelook limit &lt;jogador&gt; — consulta limite e uso</li>
 * </ul>
 */
public final class CloseLookCommands {
    private CloseLookCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("closelook")
                .then(Commands.literal("invites").executes(CloseLookCommands::openInvites))
                .then(Commands.literal("compat").executes(CloseLookCommands::compat))
                .then(Commands.literal("backups").executes(c -> {
                    br.com.closelook.core.BackupService.sendList(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("admin").requires(AdminPermissions::isAdmin).executes(c -> {
                    br.com.closelook.core.AdminService.open(c.getSource().getPlayerOrException());
                    return 1;
                }))
                // Administração: grava um nome (verdadeiro ou inventado) como DNA no copo/frasco/amostra da mão.
                .then(Commands.literal("dna").requires(AdminPermissions::isAdmin)
                        .then(Commands.argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                            var p = c.getSource().getPlayerOrException();
                            String name = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name").trim();
                            if (name.isEmpty() || name.length() > 32 || !br.com.closelook.core.LabService.setDna(p, name)) {
                                c.getSource().sendFailure(net.minecraft.network.chat.Component.translatable("closelook.command.dna.fail"));
                                return 0;
                            }
                            c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.command.dna.ok", name), false);
                            return 1;
                        })))
                // Quem pode desenhar no papelzinho de ícones: todos, ou um jogador.
                .then(Commands.literal("icons").requires(AdminPermissions::isAdmin)
                        .then(icons("on", true)).then(icons("off", false)))
                // Cópias de segurança das caixas e maletas.
                .then(Commands.literal("case").requires(AdminPermissions::isAdmin)
                        .then(Commands.literal("list").executes(c -> listCases(c, ""))
                                .then(Commands.argument("text", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                        .executes(c -> listCases(c, com.mojang.brigadier.arguments.StringArgumentType.getString(c, "text")))))
                        .then(Commands.literal("restore").then(Commands.argument("id", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(c -> restoreCase(c, 1))
                                .then(Commands.argument("copy", IntegerArgumentType.integer(1, br.com.closelook.carry.CaseVault.KEEP))
                                        .executes(c -> restoreCase(c, IntegerArgumentType.getInteger(c, "copy")))))))
                .then(Commands.literal("limit")
                        .requires(AdminPermissions::isAdmin)
                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                .executes(CloseLookCommands::queryLimit)
                                .then(Commands.literal("reset").executes(c -> setLimit(c, -1)))
                                .then(Commands.argument("value", IntegerArgumentType.integer(0, 1000))
                                        .executes(c -> setLimit(c, IntegerArgumentType.getInteger(c, "value")))))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> icons(String name, boolean on) {
        return Commands.literal(name).executes(c -> {
            br.com.closelook.config.CloseLookConfig.SERVER.playerIcons.set(on);
            c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable(on ? "closelook.icon.all_on" : "closelook.icon.all_off"), true);
            return 1;
        }).then(Commands.argument("player", net.minecraft.commands.arguments.EntityArgument.player()).executes(c -> {
            var p = net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player");
            p.removeTag(on ? br.com.closelook.item.PaperIconItem.DENIED : br.com.closelook.item.PaperIconItem.ALLOWED);
            p.addTag(on ? br.com.closelook.item.PaperIconItem.ALLOWED : br.com.closelook.item.PaperIconItem.DENIED);
            c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable(on ? "closelook.icon.one_on" : "closelook.icon.one_off", p.getDisplayName()), true);
            return 1;
        }));
    }

    private static int listCases(CommandContext<CommandSourceStack> c, String text) {
        var found = br.com.closelook.carry.CaseVault.get(c.getSource().getServer()).list(text);
        c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.case.list", found.size()), false);
        for (var e : found.subList(0, Math.min(10, found.size()))) {
            String id = e.id().toString().substring(0, 8);
            c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.case.list.row", id, e.name(), e.who(),
                    new java.text.SimpleDateFormat("dd/MM HH:mm").format(new java.util.Date(e.time())), e.stacks(), e.copies())
                    .withStyle(s -> s.withColor(net.minecraft.ChatFormatting.GRAY).withClickEvent(new net.minecraft.network.chat.ClickEvent(
                            net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND, "/closelook case restore " + id))), false);
        }
        return found.size();
    }

    private static int restoreCase(CommandContext<CommandSourceStack> c, int n) throws CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        var s = br.com.closelook.carry.CaseVault.get(c.getSource().getServer()).copy(com.mojang.brigadier.arguments.StringArgumentType.getString(c, "id"), n);
        if (s == null || s.isEmpty()) {
            c.getSource().sendFailure(net.minecraft.network.chat.Component.translatable("closelook.case.restore.fail"));
            return 0;
        }
        c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.case.restore.ok", s.getHoverName()), true);
        if (!p.getInventory().add(s)) p.drop(s, false);
        return 1;
    }

    private static int openInvites(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        SharingService.sendInviteList(c.getSource().getPlayerOrException());
        return 1;
    }

    private static int queryLimit(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        InvestigationStorage storage = InvestigationStorage.get(c.getSource().getServer());
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(c, "player");
        for (GameProfile gp : profiles) {
            int used = InvestigationManager.ownedCount(storage, gp.getId());
            int limit = InvestigationManager.limitFor(storage, gp.getId(), InvestigationManager.defaultLimit());
            boolean custom = storage.player(gp.getId()).limitOverride() >= 0;
            c.getSource().sendSuccess(() -> Component.translatable(custom ? "closelook.command.limit.query_custom"
                    : "closelook.command.limit.query_default", gp.getName(), used, limit), false);
        }
        return profiles.size();
    }

    private static int setLimit(CommandContext<CommandSourceStack> c, int value) throws CommandSyntaxException {
        InvestigationStorage storage = InvestigationStorage.get(c.getSource().getServer());
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(c, "player");
        for (GameProfile gp : profiles) {
            storage.player(gp.getId()).setLimitOverride(value);
            storage.player(gp.getId()).setLastKnownName(gp.getName());
            storage.setDirty();
            if (value < 0) {
                c.getSource().sendSuccess(() -> Component.translatable("closelook.command.limit.reset", gp.getName(),
                        InvestigationManager.defaultLimit()), true);
            } else {
                c.getSource().sendSuccess(() -> Component.translatable("closelook.command.limit.set", gp.getName(), value), true);
            }
        }
        return profiles.size();
    }

    /** Integrações ativas e o nível de suporte do item na mão (nativo, genérico ou não suportado). */
    private static int compat(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        for (var a : br.com.closelook.compat.CompatRegistry.books()) rows.add(new String[]{"book", a.id(), a.level().translationKey()});
        for (var a : br.com.closelook.compat.CompatRegistry.cameras()) rows.add(new String[]{"camera", a.id(), a.level().translationKey()});
        for (var a : br.com.closelook.compat.CompatRegistry.inventories()) rows.add(new String[]{"inventory", a.id(), a.level().translationKey()});
        for (var a : br.com.closelook.compat.CompatRegistry.storages()) rows.add(new String[]{"storage", a.id(), a.level().translationKey()});
        src.sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.compat.title"), false);
        for (String[] r : rows)
            src.sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.compat.row",
                    net.minecraft.network.chat.Component.translatable("closelook.compat.kind." + r[0]), r[1],
                    net.minecraft.network.chat.Component.translatable(r[2])), false);
        boolean curios = net.minecraftforge.fml.ModList.get().isLoaded(br.com.closelook.compat.CompatRegistry.CURIOS);
        src.sendSuccess(() -> net.minecraft.network.chat.Component.translatable(curios
                ? (br.com.closelook.compat.CompatRegistry.curios() != null ? "closelook.compat.curios.active" : "closelook.compat.curios.failed")
                : "closelook.compat.curios.absent"), false);
        if (src.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && !p.getMainHandItem().isEmpty()) {
            var stack = p.getMainHandItem();
            var level = br.com.closelook.compat.CompatRegistry.level(stack);
            src.sendSuccess(() -> net.minecraft.network.chat.Component.translatable("closelook.compat.held", stack.getHoverName(),
                    net.minecraft.network.chat.Component.translatable(level.translationKey())), false);
        }
        return rows.size();
    }
}
