package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.admin.AdminManager;
import br.com.closelook.admin.AdminPermissions;
import br.com.closelook.admin.AdminStorage;
import br.com.closelook.admin.DocumentDiff;
import br.com.closelook.admin.NbtJson;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLineage;
import br.com.closelook.document.DocumentRevision;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.event.LoreEvents;
import br.com.closelook.investigation.HistoryEntry;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.lore.LoreEvent;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.network.AccessContext;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.DocumentView;
import br.com.closelook.network.packets.S2CAdminData;
import br.com.closelook.sharing.InvestigationMember;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Painel administrativo da DM, dirigido pelo servidor: cada aba é montada aqui (linhas, detalhes e ações) e
 * toda ação é revalidada. Nada é enviado a quem não é administrador — em especial a Visão da Verdade.
 */
public final class AdminService {
    public enum Tab {DASHBOARD, LORE, DOCUMENTS, PLAYERS, INVESTIGATIONS, TRUTH, EVIDENCE, BOOKS, DRINKS, AUDIT, TOOLS, GUIDE;

        /** A aba das bebidas só existe com um mod de efeitos instalado. */
        public boolean shown() {
            return this != DRINKS || br.com.closelook.api.DrinkRules.active() != null;
        }
    }

    public static final int MAX_ROWS = 200;
    private static final String FILE_PREFIX = "file:";

    private AdminService() {
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    private static String date(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(t));
    }

    public static Path exportsDir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(CloseLook.MODID).resolve("exports");
    }

    // ------------------------------------------------------------------ montagem da resposta

    /** Conteúdo de uma aba: linhas (lista à esquerda), detalhes e ações do item selecionado. */
    private static final class Data {
        final CompoundTag tag = new CompoundTag();
        final ListTag rows = new ListTag(), detail = new ListTag(), actions = new ListTag();
        int total;

        /** Linha da lista; o retorno (nulo se passou do limite) aceita enfeites do card: ícone, foto e estado. */
        CompoundTag row(String id, Component label, Component sub) {
            total++;
            if (rows.size() >= MAX_ROWS) return null;
            CompoundTag r = new CompoundTag();
            r.putString("id", id);
            r.putString("l", Component.Serializer.toJson(label));
            r.putString("s", Component.Serializer.toJson(sub));
            rows.add(r);
            return r;
        }

        void line(Component c) {
            detail.add(StringTag.valueOf(Component.Serializer.toJson(c)));
        }

        void line(String key, Object... args) {
            line(Component.translatable(key, args));
        }

        void action(String op, Component label, String kind, String value, @Nullable Component confirm) {
            CompoundTag a = new CompoundTag();
            a.putString("op", op);
            a.putString("l", Component.Serializer.toJson(label));
            a.putString("k", kind);
            a.putString("v", value == null ? "" : value);
            if (confirm != null) a.putString("c", Component.Serializer.toJson(confirm));
            actions.add(a);
        }

        void button(String op, String key, Object... args) {
            action(op, Component.translatable(key, args), "button", "", null);
        }

        void toggle(String op, String key, boolean on) {
            action(op, Component.literal((on ? "☑ " : "☐ ")).append(Component.translatable(key)), "button", "", null);
        }

        void text(String op, String key, String value) {
            action(op, Component.translatable(key), "text", value, null);
        }

        void multiline(String op, String key, String value) {
            action(op, Component.translatable(key), "multiline", value, null);
        }

        void confirm(String op, String key, Component question) {
            action(op, Component.translatable(key), "confirm", "", question);
        }

        void confirm(String op, Component label, String value, Component question) {
            action(op, label, "confirm", value, question);
        }

        CompoundTag build(Tab tab, String query, String selected) {
            tag.putString("tab", tab.name());
            tag.putString("query", query);
            tag.putString("sel", selected);
            tag.putInt("total", total);
            tag.put("rows", rows);
            tag.put("detail", detail);
            tag.put("actions", actions);
            return tag;
        }
    }

    // ------------------------------------------------------------------ entrada

    public static void open(ServerPlayer player) {
        send(player, Tab.DASHBOARD, "", "");
    }

    /** Ação pedida pelo cliente; sempre termina reenviando a aba (atualizada). */
    public static void handle(ServerPlayer player, Tab tab, String op, String target, String value, String query) {
        if (!AdminPermissions.isAdmin(player)) {
            player.displayClientMessage(Component.translatable("closelook.admin.denied"), true);
            return;
        }
        String selected = target == null ? "" : target;
        try {
            String next = perform(player, tab, op, selected, value == null ? "" : value);
            if (next != null) {
                // Ações de "ir para" trocam de aba: "TAB|id"
                int bar = next.indexOf('|');
                if (bar > 0) {
                    send(player, Tab.valueOf(next.substring(0, bar)), "", next.substring(bar + 1));
                    return;
                }
                selected = next;
            }
        } catch (RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: falha na ação administrativa {} {}", tab, op, e);
            player.displayClientMessage(Component.translatable("closelook.admin.failed"), false);
        }
        send(player, tab, query == null ? "" : query, selected);
    }

    public static void send(ServerPlayer player, Tab tab, String query, String selected) {
        if (!AdminPermissions.isAdmin(player)) return;
        NetworkHandler.sendTo(player, new S2CAdminData(build(player, tab, query, selected)));
    }

    private static void audit(ServerPlayer p, String action, String target, String detail) {
        AdminStorage.get(p.server).log(now(), p.getUUID(), p.getGameProfile().getName(), action, target, detail);
    }

    private static void message(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(Component.translatable(key, args), true);
    }

    @Nullable
    private static UUID uuid(String s) {
        try {
            return s == null || s.isEmpty() ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    private static Investigation investigationByName(InvestigationStorage s, String name) {
        String n = name.trim();
        for (Investigation inv : s.all()) if (inv.name().equalsIgnoreCase(n)) return inv;
        UUID id = uuid(n);
        return id == null ? null : s.get(id);
    }

    @Nullable
    private static PlayerInvestigationData playerByName(InvestigationStorage s, String name) {
        String n = name.trim();
        for (PlayerInvestigationData p : s.players()) if (p.lastKnownName().equalsIgnoreCase(n)) return p;
        return null;
    }

    private static String playerName(InvestigationStorage s, @Nullable UUID id) {
        if (id == null) return "—";
        PlayerInvestigationData p = s.findPlayer(id);
        return p == null || p.lastKnownName().isEmpty() ? id.toString().substring(0, 8) : p.lastKnownName();
    }

    // ------------------------------------------------------------------ ações

    /** Executa a ação; devolve a nova seleção (ou "ABA|id" para trocar de aba), ou null para manter. */
    @Nullable
    private static String perform(ServerPlayer p, Tab tab, String op, String target, String value) {
        MinecraftServer server = p.server;
        AdminManager.Stores s = AdminManager.Stores.of(server);
        long now = now();
        String me = p.getGameProfile().getName();
        switch (op) {
            case "", "select", "search" -> {
                return null;
            }
            case "goto" -> {
                return value;
            }
            default -> {
            }
        }
        switch (tab) {
            case EVIDENCE -> {
                if (op.equals("restore")) restoreEvidence(p, target);
                return null;
            }
            case BOOKS -> {
                return books(p, op, target, value);
            }
            case DRINKS -> {
                return drinks(p, op, target, value);
            }
            case LORE -> {
                if (op.equals("mark")) {
                    ItemStack held = p.getMainHandItem();
                    LoreManager.MarkResult r = LoreManager.mark(s.lore(), held, p.getUUID(), me, p.blockPosition(),
                            p.level().dimension().location().toString(), now);
                    if (r.status() == BoardStatus.LIMIT_REACHED) message(p, "closelook.lore.error.stack");
                    else if (r.status() == BoardStatus.INVALID) message(p, "closelook.lore.error.empty");
                    else if (r.status() == BoardStatus.ALREADY_DONE) message(p, "closelook.lore.already_marked");
                    if (r.object() == null) return null;
                    if (r.ok()) {
                        audit(p, "lore_marked", r.object().name, r.object().id.toString());
                        message(p, "closelook.lore.marked", r.object().name);
                    }
                    return r.object().id.toString();
                }
                LoreObject o = s.lore().get(uuid(target));
                if (o == null) return null;
                switch (op) {
                    case "name" -> {
                        String n = LoreManager.cleanName(value);
                        if (n.isEmpty()) return null;
                        o.name = n;
                    }
                    case "desc" -> o.description = LoreManager.cleanDescription(value);
                    case "category" -> o.category = LoreManager.cleanCategory(value);
                    case "importance" -> o.importance = LoreObject.Importance.values()[(o.importance.ordinal() + 1) % LoreObject.Importance.values().length];
                    case "outline" -> o.outline = !o.outline;
                    case "color" -> {
                        int c = LoreManager.parseColor(value);
                        if (c < 0) {
                            message(p, "closelook.lore.error.color");
                            return null;
                        }
                        o.color = c;
                    }
                    case "investigation" -> {
                        if (value.isBlank()) o.investigation = null;
                        else {
                            Investigation inv = investigationByName(s.investigations(), value);
                            if (inv == null) {
                                message(p, "closelook.admin.not_found");
                                return null;
                            }
                            o.investigation = inv.id();
                        }
                    }
                    default -> {
                        return null;
                    }
                }
                s.lore().setDirty();
                audit(p, "lore_" + op, o.name, value);
                if (op.equals("outline") || op.equals("color")) LoreEvents.refreshLoaded(server, o);
                return null;
            }
            case DOCUMENTS -> {
                UUID id = uuid(target.split("#", 2)[0]);
                Document d = s.documents().get(id);
                if (d == null) return null;
                switch (op) {
                    case "open" -> {
                        DocumentService.open(p, DocContext.admin(id), DocumentView.Mode.OPEN);
                        return null;
                    }
                    case "official" -> d.setOfficial(!d.isOfficial());
                    case "lock" -> d.setEditLocked(!d.isEditLocked());
                    case "archive" -> d.setArchived(!d.isArchived());
                    case "compare" -> {
                        return id + "#" + value.trim();
                    }
                    default -> {
                        return null;
                    }
                }
                s.documents().put(d);
                DocumentService.changed(server, d, p.getUUID());
                audit(p, "document_" + op, d.title(), id.toString());
                return null;
            }
            case PLAYERS -> {
                UUID id = uuid(target);
                if (id == null) return null;
                PlayerInvestigationData pd = s.investigations().player(id);
                switch (op) {
                    case "limit_up" -> pd.setLimitOverride(InvestigationManager.limitFor(s.investigations(), id, InvestigationManager.defaultLimit()) + 1);
                    case "limit_down" -> pd.setLimitOverride(Math.max(0, InvestigationManager.limitFor(s.investigations(), id, InvestigationManager.defaultLimit()) - 1));
                    case "limit_reset" -> pd.setLimitOverride(-1);
                    case "lock" -> pd.setEditLocked(!pd.isEditLocked());
                    case "restore_backup" -> {
                        java.time.LocalDate day = BackupService.day(value);
                        if (day != null) BackupService.restore(p, id, day, null);
                        return null;
                    }
                    case "admin" -> {
                        List<String> list = new ArrayList<>(CloseLookConfig.SERVER.adminPlayers.get());
                        boolean removed = list.removeIf(x -> x.trim().equalsIgnoreCase(id.toString()));
                        if (!removed) list.add(id.toString());
                        CloseLookConfig.SERVER.adminPlayers.set(list);
                        CloseLookConfig.SERVER.adminPlayers.save();
                    }
                    default -> {
                        return null;
                    }
                }
                s.investigations().setDirty();
                audit(p, "player_" + op, pd.lastKnownName(), id.toString());
                for (Investigation inv : s.investigations().all())
                    if (inv.isOwner(id) || inv.members().containsKey(id)) InvestigationSync.changed(server, inv.id());
                return null;
            }
            case INVESTIGATIONS -> {
                UUID id = uuid(target);
                Investigation inv = s.investigations().get(id);
                if (inv == null) return null;
                switch (op) {
                    case "open" -> {
                        InvestigationAccess.sendView(p, id, AccessContext.RECORDER);
                        return null;
                    }
                    case "lock" -> {
                        inv.setLocked(!inv.isLocked());
                        inv.touch(now, p.getUUID(), me, inv.isLocked() ? "locked" : "unlocked", "");
                    }
                    case "archive" -> {
                        inv.setArchived(!inv.isArchived());
                        inv.touch(now, p.getUUID(), me, inv.isArchived() ? "archived" : "restored", "");
                    }
                    case "duplicate" -> {
                        Investigation copy = AdminManager.duplicate(s.investigations(), inv, p.getUUID(), me, now);
                        audit(p, "investigation_duplicated", inv.name(), copy.name());
                        message(p, "closelook.admin.duplicated", copy.name());
                        return copy.id().toString();
                    }
                    case "transfer" -> {
                        PlayerInvestigationData target2 = playerByName(s.investigations(), value);
                        if (target2 == null || !AdminManager.transfer(s.investigations(), inv, target2.playerId(), target2.lastKnownName(),
                                p.getUUID(), me, now)) {
                            message(p, "closelook.admin.not_found");
                            return null;
                        }
                    }
                    case "delete" -> {
                        if (!value.trim().equals(inv.name())) {
                            message(p, "closelook.admin.confirm_mismatch");
                            return null;
                        }
                        AdminManager.delete(s, id);
                        InvestigationSync.changed(server, id);
                        audit(p, "investigation_deleted", inv.name(), id.toString());
                        message(p, "closelook.admin.deleted", inv.name());
                        return "";
                    }
                    default -> {
                        return null;
                    }
                }
                s.investigations().setDirty();
                InvestigationSync.changed(server, id);
                audit(p, "investigation_" + op, inv.name(), value);
                return null;
            }
            case TRUTH -> {
                if (op.equals("new")) {
                    String title = LoreManager.cleanName(value);
                    if (title.isEmpty()) return null;
                    AdminStorage.TruthEntry e = new AdminStorage.TruthEntry(UUID.randomUUID(), AdminStorage.TruthCategory.EVENT, title, now, me);
                    s.admin().putTruth(e);
                    audit(p, "truth_created", title, "");
                    return e.id.toString();
                }
                AdminStorage.TruthEntry e = s.admin().truth(uuid(target));
                if (e == null) return null;
                switch (op) {
                    case "title" -> {
                        String t = LoreManager.cleanName(value);
                        if (t.isEmpty()) return null;
                        e.title = t;
                    }
                    case "text" -> e.text = TruthText.clean(value);
                    case "category" -> e.category = AdminStorage.TruthCategory.values()[(e.category.ordinal() + 1) % AdminStorage.TruthCategory.values().length];
                    case "investigation" -> {
                        if (value.isBlank()) e.investigation = null;
                        else {
                            Investigation inv = investigationByName(s.investigations(), value);
                            if (inv == null) {
                                message(p, "closelook.admin.not_found");
                                return null;
                            }
                            e.investigation = inv.id();
                        }
                    }
                    case "delete" -> {
                        s.admin().removeTruth(e.id);
                        audit(p, "truth_deleted", e.title, "");
                        return "";
                    }
                    default -> {
                        return null;
                    }
                }
                e.modifiedAt = now;
                e.modifiedByName = me;
                s.admin().setDirty();
                audit(p, "truth_" + op, e.title, "");
                return null;
            }
            case TOOLS -> {
                return tools(p, s, op, target, now);
            }
            default -> {
                return null;
            }
        }
    }

    private static final class TruthText {
        static final int MAX = 4000;

        static String clean(String raw) {
            String s = raw == null ? "" : raw.replace("\r", "").replaceAll("[\\p{Cntrl}&&[^\n]]", "").strip();
            return s.length() > MAX ? s.substring(0, MAX) : s;
        }
    }

    @Nullable
    private static String tools(ServerPlayer p, AdminManager.Stores s, String op, String target, long now) {
        Path dir = exportsDir(p.server);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date(now));
        try {
            switch (op) {
                case "export" -> {
                    Files.createDirectories(dir);
                    Path file = dir.resolve("export-" + stamp + ".json");
                    String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                            .toJson(NbtJson.toJson(AdminManager.export(s, now)));
                    Files.writeString(file, json, StandardCharsets.UTF_8);
                    audit(p, "export", file.getFileName().toString(), "");
                    message(p, "closelook.admin.exported", file.getFileName().toString());
                    return FILE_PREFIX + file.getFileName();
                }
                case "report" -> {
                    Files.createDirectories(dir);
                    Path file = dir.resolve("report-" + stamp + ".txt");
                    Files.writeString(file, AdminManager.report(s, now), StandardCharsets.UTF_8);
                    audit(p, "report", file.getFileName().toString(), "");
                    message(p, "closelook.admin.report_written", file.getFileName().toString());
                    return FILE_PREFIX + file.getFileName();
                }
                case "duplicates" -> {
                    return "duplicates";
                }
                case "import" -> {
                    Path file = exportFile(p.server, target);
                    if (file == null) return null;
                    CompoundTag bundle = (CompoundTag) NbtJson.fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
                    AdminManager.ImportResult r = AdminManager.importBundle(s, bundle);
                    if (r.error() != null) {
                        message(p, "closelook.admin.import_invalid");
                        return null;
                    }
                    audit(p, "import", file.getFileName().toString(), r.added() + " / ignorados " + r.skipped());
                    message(p, "closelook.admin.imported", r.totalAdded());
                    return null;
                }
                default -> {
                    return null;
                }
            }
        } catch (IOException | RuntimeException e) {
            CloseLook.LOGGER.error("Close Look: ferramenta administrativa {} falhou", op, e);
            message(p, "closelook.admin.failed");
            return null;
        }
    }

    /** Arquivo da pasta de exportações escolhido na lista (nunca fora dela). */
    @Nullable
    private static Path exportFile(MinecraftServer server, String target) {
        if (target == null || !target.startsWith(FILE_PREFIX)) return null;
        String name = target.substring(FILE_PREFIX.length());
        if (!name.matches("[A-Za-z0-9._-]+\\.json")) return null;
        Path dir = exportsDir(server).normalize();
        Path file = dir.resolve(name).normalize();
        return file.startsWith(dir) && Files.isRegularFile(file) ? file : null;
    }

    // ------------------------------------------------------------------ abas

    public static CompoundTag build(ServerPlayer player, Tab tab, String query, String selected) {
        AdminManager.Stores s = AdminManager.Stores.of(player.server);
        Data d = new Data();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        switch (tab) {
            case DASHBOARD -> dashboard(s, d);
            case LORE -> lore(s, d, q, selected);
            case DOCUMENTS -> documents(s, d, q, selected);
            case PLAYERS -> players(player.server, s, d, q, selected);
            case INVESTIGATIONS -> investigations(s, d, q, selected);
            case TRUTH -> truth(s, d, q, selected);
            case EVIDENCE -> evidence(player.server, d, q, selected);
            case BOOKS -> books(player.server, d, q, selected);
            case AUDIT -> audit(s, d, q, selected);
            case DRINKS -> drinks(player.server, d, q, selected);
            case GUIDE -> guide(d, q, selected);
            case TOOLS -> tools(player.server, s, d, query == null ? "" : query, selected);
        }
        return d.build(tab, query == null ? "" : query, selected == null ? "" : selected);
    }

    // ------------------------------------------------------------------ guia

    private static void guide(Data d, String q, String selected) {
        List<AdminGuide.Topic> all = AdminGuide.topics();
        AdminGuide.Topic one = null;
        for (AdminGuide.Topic t : all) {
            if (AdminGuide.matches(t, q)) d.row(t.id(), t.title(), t.sub());
            if (t.id().equals(selected)) one = t;
        }
        if (one == null) one = all.get(0);
        d.line(one.title());
        d.line(Component.empty());
        d.line(one.text());
        var items = one.found();
        if (items.isEmpty()) return;
        d.line(Component.empty());
        d.line("closelook.guide.items");
        for (var i : items)
            d.line(Component.literal("• ").append(i.getDescription()).append(Component.literal("  " + net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(i))
                    .withStyle(net.minecraft.ChatFormatting.GRAY)));
    }

    // ------------------------------------------------------------------ bebidas (com o mod de efeitos)

    private static Component drinkName(String id) {
        var key = net.minecraft.resources.ResourceLocation.tryParse(id);
        var item = key == null ? null : net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(key);
        return item == null || item == net.minecraft.world.item.Items.AIR ? Component.literal(id) : item.getDescription();
    }

    private static void drinks(MinecraftServer server, Data d, String q, String selected) {
        var rules = br.com.closelook.api.DrinkRules.active();
        if (rules == null) return;
        for (String id : rules.drinks(server)) {
            if (!AdminGuide.matchesItem(id, q)) continue;
            var r = rules.rule(server, id);
            d.row(id, drinkName(id), r.chance() == 0 ? Component.translatable("closelook.admin.drinks.none")
                    : Component.translatable("closelook.admin.drinks.row", r.chance(), Component.translatable("closelook.admin.drinks.strength." + r.strength())));
        }
        if (selected == null || selected.isEmpty()) {
            d.line("closelook.admin.drinks.hint");
            d.button("hand", "closelook.admin.drinks.hand");
            d.button("diseases", "closelook.admin.drinks.diseases");
            return;
        }
        var r = rules.rule(server, selected);
        d.line(drinkName(selected));
        d.line(Component.literal(selected).withStyle(net.minecraft.ChatFormatting.GRAY));
        d.line(Component.empty());
        d.line("closelook.admin.drinks.chance_is", r.chance());
        d.line("closelook.admin.drinks.strength_is", Component.translatable("closelook.admin.drinks.strength." + r.strength()));
        d.line("closelook.admin.drinks.extra_is", rules.extraName(r.extra()));
        d.line(Component.empty());
        d.line("closelook.admin.drinks.help");
        d.text("chance", "closelook.admin.drinks.chance", Integer.toString(r.chance()));
        d.button("less", "closelook.admin.drinks.less");
        d.button("more", "closelook.admin.drinks.more");
        d.button("strength", "closelook.admin.drinks.strength");
        d.button("extra", "closelook.admin.drinks.extra");
        d.button("default", "closelook.admin.drinks.default");
        d.button("hand", "closelook.admin.drinks.hand");
        d.button("diseases", "closelook.admin.drinks.diseases");
    }

    @Nullable
    private static String drinks(ServerPlayer p, String op, String target, String value) {
        var rules = br.com.closelook.api.DrinkRules.active();
        if (rules == null) return null;
        if (op.equals("diseases")) {
            rules.openDiseases(p);
            return null;
        }
        if (op.equals("hand")) {
            ItemStack held = p.getMainHandItem();
            // Um copo cheio vale pela bebida que está nele.
            if (br.com.closelook.world.Drink.filled(held)) held = br.com.closelook.world.Drink.contents(held);
            if (held.isEmpty() || held.getItem() instanceof net.minecraft.world.item.PotionItem) {
                message(p, "closelook.admin.drinks.bad_hand");
                return null;
            }
            String id = String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(held.getItem()));
            if (!rules.drinks(p.server).contains(id)) {
                rules.set(p.server, id, new br.com.closelook.api.DrinkRules.Rule(50, 1, ""));
                audit(p, "drink_rule", id, "50% 1");
            }
            return id;
        }
        if (!rules.drinks(p.server).contains(target)) return "";
        var r = rules.rule(p.server, target);
        int chance = r.chance(), strength = r.strength();
        String extra = r.extra();
        switch (op) {
            case "chance" -> {
                try {
                    chance = Integer.parseInt(value.replace("%", "").trim());
                } catch (NumberFormatException e) {
                    chance = -1;
                }
                if (chance < 0 || chance > 100) {
                    message(p, "closelook.admin.drinks.bad_chance");
                    return null;
                }
            }
            case "less" -> chance = Math.max(0, chance - 10);
            case "more" -> chance = Math.min(100, chance + 10);
            case "strength" -> strength = strength % 3 + 1;
            case "extra" -> {
                List<String> all = rules.extras();
                extra = all.get((all.indexOf(extra) + 1) % all.size());
            }
            case "default" -> {
                rules.set(p.server, target, null);
                audit(p, "drink_rule", target, "default");
                return rules.drinks(p.server).contains(target) ? null : "";
            }
            default -> {
                return null;
            }
        }
        rules.set(p.server, target, new br.com.closelook.api.DrinkRules.Rule(chance, strength, extra));
        audit(p, "drink_rule", target, chance + "% " + strength + (extra.isEmpty() ? "" : " " + extra));
        return null;
    }

    // ------------------------------------------------------------------ catálogo de livros importados

    private static void books(MinecraftServer server, Data d, String q, String selected) {
        var storage = br.com.closelook.book.BookStorage.get(server);
        List<br.com.closelook.book.BookStorage.Info> all = new ArrayList<>(storage.catalog());
        all.sort(Comparator.comparingLong(br.com.closelook.book.BookStorage.Info::uploadedAt).reversed());
        for (var b : all)
            if (match(q, b.title(), b.author(), b.uploaderName(), b.uploaderAccount(), b.key()))
                d.row(b.key(), Component.literal(b.title()), uploader(b));
        var one = selected == null ? null : storage.info(selected);
        if (one != null) {
            d.line(Component.literal(one.title()));
            if (!one.author().isEmpty()) d.line(Component.literal(one.author()));
            d.line(Component.empty());
            d.line("closelook.admin.books.display", one.uploader() == null ? "—" : one.uploaderName());
            d.line("closelook.admin.books.account", one.uploader() == null ? "—" : one.uploaderAccount());
            if (one.uploader() != null) d.line("closelook.admin.field.id", one.uploader().toString());
            if (one.uploadedAt() > 0) d.line("closelook.admin.books.at", date(one.uploadedAt()));
            d.line("closelook.admin.books.size", one.pages(), one.images().size());
            d.button("give", "closelook.admin.books.give");
            d.confirm("delete", "closelook.admin.books.delete", Component.translatable("closelook.admin.books.delete_q", one.title()));
            d.button("settings", "closelook.admin.books.settings");
            return;
        }
        d.line("closelook.admin.books.count", all.size());
        d.line("closelook.admin.books.limit_is", BookService.limit());
        d.line("closelook.admin.books.hint");
        d.toggle("allow", "closelook.admin.books.allow", CloseLookConfig.SERVER.allowBookImport.get());
        d.text("limit", "closelook.admin.books.limit", Integer.toString(BookService.limit()));
    }

    private static Component uploader(br.com.closelook.book.BookStorage.Info b) {
        return b.uploader() == null ? Component.translatable("closelook.admin.books.unknown")
                : Component.literal(b.uploaderName().equals(b.uploaderAccount()) ? b.uploaderAccount() : b.uploaderName() + " (" + b.uploaderAccount() + ")");
    }

    @Nullable
    private static String books(ServerPlayer p, String op, String target, String value) {
        var storage = br.com.closelook.book.BookStorage.get(p.server);
        switch (op) {
            case "settings" -> {
                return "";
            }
            case "allow" -> {
                boolean on = !CloseLookConfig.SERVER.allowBookImport.get();
                CloseLookConfig.SERVER.allowBookImport.set(on);
                CloseLookConfig.SERVER.allowBookImport.save();
                audit(p, "book_import", Boolean.toString(on), "");
            }
            case "limit" -> {
                int n;
                try {
                    n = Integer.parseInt(value.trim());
                } catch (NumberFormatException e) {
                    n = -1;
                }
                if (n < 0 || n > 10000) {
                    message(p, "closelook.admin.books.bad_limit");
                    return null;
                }
                CloseLookConfig.SERVER.booksPerPlayer.set(n);
                CloseLookConfig.SERVER.booksPerPlayer.save();
                audit(p, "book_limit", Integer.toString(n), "");
            }
            case "give" -> {
                var c = storage.content(target);
                if (c == null) return "";
                ItemStack out = BookService.bound(storage, c);
                if (!p.getInventory().add(out)) p.drop(out, false);
                message(p, "closelook.admin.books.given");
            }
            case "delete" -> {
                var info = storage.info(target);
                if (info == null) return "";
                try {
                    if (!BookService.delete(p.server, target)) {
                        message(p, "closelook.admin.books.busy");
                        return null;
                    }
                } catch (IOException e) {
                    CloseLook.LOGGER.error("Close Look: falha ao apagar o livro {}", target, e);
                    message(p, "closelook.admin.failed");
                    return null;
                }
                audit(p, "book_deleted", info.title(), info.uploaderAccount() + " " + target);
                message(p, "closelook.admin.books.deleted");
                return "";
            }
            default -> {
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ provas (carimbos e gravações)

    private static void evidence(MinecraftServer server, Data d, String q, String selected) {
        EvidenceRegistry reg = EvidenceRegistry.get(server);
        br.com.closelook.audio.RecordingStore store = br.com.closelook.audio.RecordingStore.get(server);
        for (EvidenceRegistry.StampEntry e : reg.stamps()) {
            boolean sig = e.design().shape() == br.com.closelook.document.StampDesign.Shape.SIGNATURE;
            if (match(q, e.design().id().toString(), e.creatorName(), e.design().serial()))
                d.row("s:" + e.design().id(), Component.translatable(sig ? "closelook.admin.evidence.signature" : "closelook.admin.evidence.stamp",
                        e.design().serial()), Component.literal(e.creatorName() + " · " + date(e.createdAt())));
        }
        for (EvidenceRegistry.RecordingEntry e : reg.recordings())
            if (match(q, e.id.toString(), e.creatorName, e.label))
                d.row("r:" + e.id, Component.translatable("closelook.admin.evidence.recording",
                                e.label.isEmpty() ? e.id.toString().substring(0, 8) : e.label),
                        Component.literal(br.com.closelook.audio.CassetteTier.clock(e.lengthMs) + " / "
                                + br.com.closelook.audio.CassetteTier.clock(e.capacityMs) + " · " + e.creatorName));
        if (selected.startsWith("s:")) {
            EvidenceRegistry.StampEntry e = reg.stamp(uuid(selected.substring(2)));
            if (e == null) return;
            d.line("closelook.admin.field.id", e.design().id().toString());
            d.line("closelook.admin.created", e.creatorName(), date(e.createdAt()));
            d.line("closelook.admin.evidence.ink", String.format("#%06X", e.design().color()));
            d.line("closelook.admin.evidence.size", e.design().width() + "×" + e.design().height());
            d.confirm("restore", "closelook.admin.evidence.restore", Component.translatable("closelook.admin.evidence.restore_stamp_q"));
        } else if (selected.startsWith("r:")) {
            EvidenceRegistry.RecordingEntry e = reg.recording(uuid(selected.substring(2)));
            if (e == null) return;
            br.com.closelook.audio.Recording rec = store.get(e.id);
            d.line("closelook.admin.field.id", e.id.toString());
            d.line("closelook.admin.created", e.creatorName, date(e.createdAt));
            if (!e.label.isEmpty()) d.line(Component.literal("\u201C" + e.label + "\u201D"));
            d.line("closelook.admin.evidence.length", br.com.closelook.audio.CassetteTier.clock(e.lengthMs),
                    br.com.closelook.audio.CassetteTier.clock(e.capacityMs));
            if (e.copyOf != null) d.line("closelook.admin.evidence.copy_of", e.copyOf.toString().substring(0, 8));
            if (rec == null) d.line("closelook.admin.evidence.missing_file");
            else {
                d.line("closelook.admin.evidence.voices", rec.speakers().size(), rec.frameCount());
                d.line("closelook.admin.evidence.sounds", rec.soundCount());
                d.confirm("restore", "closelook.admin.evidence.restore", Component.translatable("closelook.admin.evidence.restore_tape_q"));
            }
        } else d.line("closelook.admin.evidence.hint");
    }

    /** Entrega ao administrador uma cópia exata do carimbo (mesma identidade) ou uma fita com cópia do áudio. */
    private static void restoreEvidence(ServerPlayer p, String target) {
        EvidenceRegistry reg = EvidenceRegistry.get(p.server);
        ItemStack out;
        if (target.startsWith("s:")) {
            EvidenceRegistry.StampEntry e = reg.stamp(uuid(target.substring(2)));
            if (e == null) return;
            boolean sig = e.design().shape() == br.com.closelook.document.StampDesign.Shape.SIGNATURE;
            out = new ItemStack(sig ? br.com.closelook.registry.ModItems.SIGNATURE_STAMP.get() : br.com.closelook.registry.ModItems.STAMP.get());
            e.design().write(out);
            audit(p, "stamp_restored", e.design().serial(), e.design().id().toString());
        } else if (target.startsWith("r:")) {
            EvidenceRegistry.RecordingEntry e = reg.recording(uuid(target.substring(2)));
            if (e == null) return;
            br.com.closelook.audio.RecordingStore store = br.com.closelook.audio.RecordingStore.get(p.server);
            br.com.closelook.audio.Recording copy = store.copy(e.id);
            if (copy == null) {
                message(p, "closelook.admin.evidence.missing_file");
                return;
            }
            br.com.closelook.audio.CassetteTier tier = br.com.closelook.audio.CassetteTier.byCapacity(e.capacityMs);
            out = new ItemStack(br.com.closelook.registry.ModItems.CASSETTES.get(tier).get());
            br.com.closelook.audio.Cassette.setRecording(out, copy.id());
            br.com.closelook.audio.Cassette.setLength(out, Math.max(e.lengthMs, copy.lengthMs()));
            br.com.closelook.audio.Cassette.setLabel(out, e.label);
            br.com.closelook.audio.Cassette.setCopy(out, e.copyOf != null);
            reg.addRecording(copy.id(), tier, e.creator, e.creatorName, e.id);
            reg.updateRecording(copy.id(), Math.max(e.lengthMs, copy.lengthMs()), e.label);
            audit(p, "recording_restored", e.label, e.id.toString());
        } else return;
        if (!p.getInventory().add(out)) p.drop(out, false);
        message(p, "closelook.admin.evidence.restored");
    }

    private static boolean match(String q, String... fields) {
        if (q.isEmpty()) return true;
        for (String f : fields) if (f != null && f.toLowerCase(Locale.ROOT).contains(q)) return true;
        return false;
    }

    private static void dashboard(AdminManager.Stores s, Data d) {
        AdminManager.Stats st = AdminManager.stats(s);
        d.line("closelook.admin.stat.investigations", st.investigations());
        d.line("closelook.admin.stat.players", st.players());
        d.line("closelook.admin.stat.documents", st.documents());
        d.line("closelook.admin.stat.copies", st.copies());
        d.line("closelook.admin.stat.sheets", st.sheets());
        d.line("closelook.admin.stat.photos", st.photos());
        d.line("closelook.admin.stat.questions", st.questions());
        d.line("closelook.admin.stat.lore", st.lore());
        d.line("closelook.admin.stat.folders", st.folders());
        d.line(Component.empty());
        d.line("closelook.admin.recent");
        record Activity(long time, Component text) {
        }
        List<Activity> all = new ArrayList<>();
        List<AdminStorage.AuditEntry> audit = s.admin().audit();
        for (int i = Math.max(0, audit.size() - 20); i < audit.size(); i++) {
            AdminStorage.AuditEntry e = audit.get(i);
            // Ação traduzida (com o código legível de reserva) em vez do código interno.
            all.add(new Activity(e.time(), Component.literal(date(e.time()) + " · " + e.actorName() + " · ")
                    .append(Component.translatableWithFallback("closelook.audit." + e.action(), e.action().replace('_', ' ')))
                    .append(e.target().isEmpty() ? "" : " · " + e.target())));
        }
        for (Investigation inv : s.investigations().all())
            for (HistoryEntry h : inv.recentHistory(5))
                all.add(new Activity(h.time(), Component.literal(date(h.time()) + " · " + h.actorName() + " · " + inv.name() + ": ")
                        .append(Component.translatableWithFallback("closelook.history." + h.action(),
                                h.action().replace('_', ' ') + (h.detail().isEmpty() ? "" : " (" + h.detail() + ")"), h.detail()))));
        all.sort(Comparator.comparingLong(Activity::time).reversed());
        if (all.isEmpty()) d.line("closelook.admin.none");
        all.stream().limit(20).forEach(a -> d.line(a.text()));
    }

    private static void lore(AdminManager.Stores s, Data d, String q, String selected) {
        d.button("mark", "closelook.admin.lore.mark");
        for (LoreObject o : s.lore().all())
            if (match(q, o.name, o.category, o.lastHolderName, o.description)) {
                LoreEvent last = o.lastEvent();
                boolean destroyed = last != null && last.kind() == LoreEvent.Kind.DESTROY;
                CompoundTag r = d.row(o.id.toString(), Component.literal(o.name), destroyed
                        ? Component.translatable("closelook.admin.lore.destroyed_row", last.detail().isEmpty() ? Component.literal("—")
                        : Component.translatable(last.detail())).withStyle(net.minecraft.ChatFormatting.DARK_RED)
                        : Component.literal((o.category.isEmpty() ? "—" : o.category) + " · ")
                        .append(Component.translatable(o.importance.translationKey())).append(" · " + (o.lastHolderName.isEmpty() ? "—" : o.lastHolderName)));
                if (r != null) {
                    r.putString("icon", o.itemId == null ? "" : o.itemId);
                    if (destroyed) r.putString("st", "destroyed");
                    Document ld = o.document == null ? null : s.documents().get(o.document);
                    if (ld != null) {
                        r.putString("dt", ld.type().name());
                        String img = WorldDocuments.coverImage(ld);
                        if (img != null && !img.isEmpty()) r.putString("img", img);
                    }
                }
            }
        LoreObject o = s.lore().get(uuid(selected));
        if (o == null) {
            d.line("closelook.admin.lore.hint");
            return;
        }
        d.line(Component.literal(o.name));
        d.line("closelook.admin.field.id", o.id.toString());
        d.line("closelook.admin.lore.item", o.itemId);
        d.line("closelook.admin.lore.category", o.category.isEmpty() ? "—" : o.category);
        d.line(Component.translatable("closelook.admin.lore.importance", Component.translatable(o.importance.translationKey())));
        d.line("closelook.admin.lore.outline", o.outline ? LoreManager.colorHex(o.color) : "—");
        Investigation linked = o.investigation == null ? null : s.investigations().get(o.investigation);
        d.line("closelook.admin.lore.investigation", linked == null ? "—" : linked.name());
        d.line("closelook.admin.created", o.createdByName, date(o.createdAt));
        if (!o.description.isEmpty()) for (String line : o.description.split("\n")) d.line(Component.literal("  " + line));
        LoreEvent seen = o.lastSeen;
        d.line("closelook.admin.lore.last_location", seen == null ? "—" : seen.x() + " " + seen.y() + " " + seen.z() + " (" + seen.dimension() + ")",
                seen == null ? "—" : date(seen.time()));
        d.line("closelook.admin.lore.last_holder", o.lastHolderName.isEmpty() ? "—" : o.lastHolderName);
        d.line("closelook.admin.lore.involved", String.join(", ", o.involved.values()));
        if (o.document != null) {
            int copies = countCopies(s.documents(), o.document);
            d.line("closelook.admin.lore.copies", copies);
        }
        long dup = o.events.stream().filter(e -> e.kind() == LoreEvent.Kind.DUPLICATE).count();
        if (dup > 0) d.line("closelook.admin.lore.duplicates", dup);
        d.line("closelook.admin.lore.history", o.events.size());
        for (int i = o.events.size() - 1; i >= Math.max(0, o.events.size() - 15); i--) {
            LoreEvent e = o.events.get(i);
            Component detail = e.detail().startsWith("closelook.") ? Component.translatable(e.detail()) : Component.literal(e.detail());
            d.line(Component.literal(date(e.time()) + " · ").append(Component.translatable(e.kind().translationKey()))
                    .append(" · " + (e.playerName().isEmpty() ? "—" : e.playerName()) + " · " + e.x() + " " + e.y() + " " + e.z() + " " + e.dimension() + " ")
                    .append(detail));
        }
        d.text("name", "closelook.admin.lore.edit_name", o.name);
        d.multiline("desc", "closelook.admin.lore.edit_desc", o.description);
        d.text("category", "closelook.admin.lore.edit_category", o.category);
        d.action("importance", Component.translatable("closelook.admin.lore.edit_importance", Component.translatable(o.importance.translationKey())),
                "button", "", null);
        d.toggle("outline", "closelook.admin.lore.edit_outline", o.outline);
        d.text("color", "closelook.admin.lore.edit_color", LoreManager.colorHex(o.color));
        d.text("investigation", "closelook.admin.lore.edit_investigation", linked == null ? "" : linked.name());
    }

    private static int countCopies(DocumentStorage docs, UUID id) {
        int n = 0;
        List<UUID> queue = new ArrayList<>(List.of(id));
        while (!queue.isEmpty() && n < 10000) {
            UUID x = queue.remove(0);
            for (DocumentStorage.Entry c : docs.childrenOf(x)) {
                n++;
                queue.add(c.id());
            }
        }
        return n;
    }

    private static void copyTree(Data d, DocumentStorage docs, UUID id, int depth, int[] budget) {
        for (DocumentStorage.Entry c : docs.childrenOf(id)) {
            if (budget[0]-- <= 0) return;
            d.line(Component.literal("  ".repeat(depth) + "└ " + c.title() + " (" + date(c.createdAt()) + ")"));
            copyTree(d, docs, c.id(), depth + 1, budget);
        }
    }

    private static void documents(AdminManager.Stores s, Data d, String q, String selected) {
        InvestigationStorage inv = s.investigations();
        // Documentos de lore cujo papel foi destruído (fogo, lava, vazio...): aparecem em vermelho.
        Map<UUID, LoreObject> destroyedLore = new HashMap<>();
        for (LoreObject o : s.lore().all()) {
            LoreEvent last = o.lastEvent();
            if (o.document != null && last != null && last.kind() == LoreEvent.Kind.DESTROY) destroyedLore.put(o.document, o);
        }
        for (DocumentStorage.Entry e : s.documents().entries()) {
            String owner = playerName(inv, e.owner());
            if (match(q, e.title(), owner, e.type().name())) {
                LoreObject lore = destroyedLore.get(e.id());
                CompoundTag r = d.row(e.id().toString(), Component.literal(e.title()), lore != null
                        ? Component.translatable("closelook.admin.lore.destroyed_row", lore.lastEvent().detail().isEmpty() ? Component.literal("—")
                        : Component.translatable(lore.lastEvent().detail())).withStyle(net.minecraft.ChatFormatting.DARK_RED)
                        : Component.translatable(e.type().translationKey()).append(" · " + owner + (e.parent() != null ? " · ⧉" : "")));
                if (r != null) {
                    r.putString("dt", e.type().name());
                    if (lore != null) r.putString("st", "destroyed");
                    if (e.type() == br.com.closelook.document.DocumentType.PHOTO) {
                        Document full = s.documents().get(e.id());
                        String img = full == null ? null : WorldDocuments.coverImage(full);
                        if (img != null && !img.isEmpty()) r.putString("img", img);
                    }
                }
            }
        }
        String[] parts = selected == null ? new String[0] : selected.split("#", 2);
        UUID id = parts.length > 0 ? uuid(parts[0]) : null;
        Document doc = s.documents().get(id);
        if (doc == null) {
            d.line("closelook.admin.documents.hint");
            return;
        }
        d.line(Component.literal(doc.title()));
        d.line("closelook.admin.field.id", doc.id().toString());
        d.line(Component.translatable("closelook.admin.documents.type", Component.translatable(doc.type().translationKey()),
                Component.translatable(doc.state().translationKey())));
        d.line("closelook.admin.documents.owner", doc.ownerName() == null ? "—" : doc.ownerName());
        d.line("closelook.admin.documents.revision", doc.revision(), date(doc.modifiedAt()), doc.pages().size());
        List<String> flags = new ArrayList<>();
        if (doc.isOfficial()) flags.add(Component.translatable("closelook.admin.documents.flag.official").getString());
        if (doc.isEditLocked()) flags.add(Component.translatable("closelook.admin.documents.flag.locked").getString());
        if (doc.isArchived()) flags.add(Component.translatable("closelook.admin.documents.flag.archived").getString());
        d.line("closelook.admin.documents.flags", flags.isEmpty() ? "—" : String.join(", ", flags));
        DocumentLineage l = doc.lineage();
        if (l != null) {
            DocumentStorage.Entry parent = s.documents().entry(l.parent()), root = s.documents().entry(l.root());
            d.line("closelook.admin.documents.lineage", parent == null ? "✕" : parent.title(), root == null ? "✕" : root.title());
        }
        int copies = countCopies(s.documents(), doc.id());
        d.line("closelook.admin.documents.copies", copies);
        copyTree(d, s.documents(), doc.id(), 1, new int[]{30});
        d.line("closelook.admin.documents.revisions", doc.revisions().size());
        for (int i = doc.revisions().size() - 1; i >= Math.max(0, doc.revisions().size() - 8); i--) {
            DocumentRevision r = doc.revisions().get(i);
            d.line(Component.literal("  #" + r.number() + " · " + date(r.time()) + " · " + r.authorName() + " · " + r.action()));
        }
        // Comparação: "id#a-b" mostra as diferenças entre as revisões a e b.
        if (parts.length == 2) {
            String[] ab = parts[1].split("-");
            DocumentRevision ra = ab.length == 2 ? doc.revision(parse(ab[0])) : null, rb = ab.length == 2 ? doc.revision(parse(ab[1])) : null;
            if (ra == null || rb == null) d.line("closelook.admin.documents.compare_invalid");
            else {
                d.line("closelook.admin.documents.compare_title", ra.number(), rb.number());
                List<DocumentDiff.Change> changes = DocumentDiff.compare(ra.pages(), rb.pages());
                if (changes.isEmpty()) d.line("closelook.admin.documents.compare_same");
                for (DocumentDiff.Change c : changes)
                    d.line(Component.literal(c.sign() + " p." + (c.page() + 1) + " " + c.text())
                            .withStyle(c.sign() == '+' ? net.minecraft.ChatFormatting.DARK_GREEN : net.minecraft.ChatFormatting.DARK_RED));
            }
        }
        d.button("open", "closelook.admin.documents.open");
        d.toggle("official", "closelook.admin.documents.official", doc.isOfficial());
        d.toggle("lock", "closelook.admin.documents.lock", doc.isEditLocked());
        d.toggle("archive", "closelook.admin.documents.archive", doc.isArchived());
        int last = doc.revision(), prev = doc.revisions().size() > 1 ? doc.revisions().get(doc.revisions().size() - 2).number() : last;
        d.text("compare", "closelook.admin.documents.compare", prev + "-" + last);
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void players(MinecraftServer server, AdminManager.Stores s, Data d, String q, String selected) {
        InvestigationStorage inv = s.investigations();
        List<PlayerInvestigationData> list = new ArrayList<>(inv.players());
        list.sort(Comparator.comparing(x -> x.lastKnownName().toLowerCase(Locale.ROOT)));
        for (PlayerInvestigationData p : list) {
            boolean online = server.getPlayerList().getPlayer(p.playerId()) != null;
            if (match(q, p.lastKnownName(), p.playerId().toString()))
                d.row(p.playerId().toString(), Component.literal(p.lastKnownName().isEmpty() ? p.playerId().toString() : p.lastKnownName()),
                        Component.translatable(online ? "closelook.admin.players.online" : "closelook.admin.players.offline"));
        }
        UUID id = uuid(selected);
        PlayerInvestigationData p = id == null ? null : inv.findPlayer(id);
        if (p == null) {
            d.line("closelook.admin.players.hint");
            return;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        boolean listed = CloseLookConfig.SERVER.adminPlayers.get().stream().anyMatch(x -> x.trim().equalsIgnoreCase(id.toString()));
        d.line(Component.literal(p.lastKnownName()));
        d.line("closelook.admin.field.id", id.toString());
        d.line(Component.translatable(online != null ? "closelook.admin.players.online" : "closelook.admin.players.offline"));
        d.line(Component.translatable("closelook.admin.players.admin", Component.translatable(
                online != null && AdminPermissions.isAdmin(online) ? "gui.yes" : listed ? "gui.yes" : "gui.no")));
        int limit = InvestigationManager.limitFor(inv, id, InvestigationManager.defaultLimit());
        d.line("closelook.admin.players.investigations", inv.ownedBy(id).size(), limit, p.limitOverride() < 0
                ? Component.translatable("closelook.admin.players.default").getString() : "");
        for (Investigation x : inv.ownedBy(id)) d.line(Component.literal("  ★ " + x.name()));
        for (Investigation x : inv.sharedWith(id)) {
            InvestigationMember m = x.members().get(id);
            d.line(Component.literal("  • " + x.name() + " (").append(Component.translatable(m.role().translationKey())).append(")"));
        }
        d.line("closelook.admin.players.documents", s.documents().countOwnedBy(id), s.characters().countOwnedBy(id), s.folders().countOwnedBy(id));
        List<String> lore = new ArrayList<>();
        for (LoreObject o : s.lore().all()) if (id.equals(o.lastHolder)) lore.add(o.name);
        d.line("closelook.admin.players.lore", lore.isEmpty() ? "—" : String.join(", ", lore));
        d.line(Component.translatable("closelook.admin.players.locked", Component.translatable(p.isEditLocked() ? "gui.yes" : "gui.no")));
        d.line("closelook.admin.players.history");
        List<AdminStorage.AuditEntry> audit = s.admin().audit();
        int shown = 0;
        for (int i = audit.size() - 1; i >= 0 && shown < 10; i--) {
            AdminStorage.AuditEntry e = audit.get(i);
            if (id.equals(e.actor()) || e.target().equalsIgnoreCase(p.lastKnownName()) || e.detail().equals(id.toString())) {
                d.line(Component.literal("  " + date(e.time()) + " · " + e.actorName() + " · " + e.action() + " · " + e.target()));
                shown++;
            }
        }
        List<java.time.LocalDate> days = BackupService.days(server, id);
        d.line("closelook.admin.players.backups", days.isEmpty() ? "—" : String.join(", ", days.stream().map(Object::toString).toList()));
        for (java.time.LocalDate day : days)
            d.confirm("restore_backup", Component.translatable("closelook.admin.players.restore_backup", day.toString()), day.toString(),
                    Component.translatable("closelook.backup.confirm_admin", p.lastKnownName(), day.toString()));
        d.button("limit_up", "closelook.admin.players.limit_up");
        d.button("limit_down", "closelook.admin.players.limit_down");
        d.button("limit_reset", "closelook.admin.players.limit_reset");
        d.toggle("lock", "closelook.admin.players.lock", p.isEditLocked());
        d.toggle("admin", "closelook.admin.players.toggle_admin", listed);
    }

    private static void investigations(AdminManager.Stores s, Data d, String q, String selected) {
        for (Investigation inv : s.investigations().all())
            if (match(q, inv.name(), inv.ownerName(), inv.description()))
                d.row(inv.id().toString(), Component.literal(inv.name()), Component.literal(inv.ownerName() + " · " + inv.elements().size()
                        + (inv.isLocked() ? " · 🔒" : "") + (inv.isArchived() ? " · ⌂" : "")));
        Investigation inv = s.investigations().get(uuid(selected));
        if (inv == null) {
            d.line("closelook.admin.investigations.hint");
            return;
        }
        d.line(Component.literal(inv.name()));
        d.line("closelook.admin.field.id", inv.id().toString());
        d.line("closelook.admin.investigations.owner", inv.ownerName());
        d.line("closelook.admin.created", inv.ownerName(), date(inv.createdAt()));
        d.line("closelook.admin.investigations.modified", date(inv.modifiedAt()), inv.revision());
        d.line("closelook.admin.investigations.content", inv.elements().size(), inv.relations().size(), s.questions().of(inv.id()).size());
        d.line(Component.translatable("closelook.admin.investigations.state",
                Component.translatable(inv.isLocked() ? "gui.yes" : "gui.no"), Component.translatable(inv.isArchived() ? "gui.yes" : "gui.no")));
        d.line("closelook.admin.investigations.members", inv.members().size());
        for (InvestigationMember m : inv.members().values())
            d.line(Component.literal("  • " + m.playerName() + " (").append(Component.translatable(m.role().translationKey())).append(")"));
        if (!inv.description().isEmpty()) d.line(Component.literal(inv.description()));
        d.line("closelook.admin.investigations.history");
        for (HistoryEntry h : inv.recentHistory(8))
            d.line(Component.literal("  " + date(h.time()) + " · " + h.actorName() + " · " + h.action() + (h.detail().isEmpty() ? "" : " · " + h.detail())));
        d.button("open", "closelook.admin.investigations.open");
        d.toggle("lock", "closelook.admin.investigations.lock", inv.isLocked());
        d.toggle("archive", "closelook.admin.investigations.archive", inv.isArchived());
        d.button("duplicate", "closelook.admin.investigations.duplicate");
        d.text("transfer", "closelook.admin.investigations.transfer", "");
        d.text("delete", "closelook.admin.investigations.delete", "");
    }

    private static void truth(AdminManager.Stores s, Data d, String q, String selected) {
        d.text("new", "closelook.admin.truth.new", "");
        for (AdminStorage.TruthEntry e : s.admin().truths())
            if (match(q, e.title, e.text))
                d.row(e.id.toString(), Component.literal(e.title), Component.translatable(e.category.translationKey()));
        AdminStorage.TruthEntry e = s.admin().truth(uuid(selected));
        if (e == null) {
            d.line("closelook.admin.truth.hint");
            return;
        }
        Investigation linked = e.investigation == null ? null : s.investigations().get(e.investigation);
        d.line(Component.literal(e.title));
        d.line(Component.translatable("closelook.admin.truth.category", Component.translatable(e.category.translationKey())));
        d.line("closelook.admin.lore.investigation", linked == null ? "—" : linked.name());
        d.line("closelook.admin.created", e.createdByName, date(e.createdAt));
        d.line("closelook.admin.truth.modified", e.modifiedByName, date(e.modifiedAt));
        d.line(Component.empty());
        for (String line : e.text.split("\n", -1)) d.line(Component.literal(line));
        d.text("title", "closelook.admin.truth.edit_title", e.title);
        d.multiline("text", "closelook.admin.truth.edit_text", e.text);
        d.action("category", Component.translatable("closelook.admin.truth.edit_category", Component.translatable(e.category.translationKey())),
                "button", "", null);
        d.text("investigation", "closelook.admin.lore.edit_investigation", linked == null ? "" : linked.name());
        d.confirm("delete", "closelook.admin.truth.delete", Component.translatable("closelook.admin.truth.confirm_delete", e.title));
    }

    private static void audit(AdminManager.Stores s, Data d, String q, String selected) {
        List<AdminStorage.AuditEntry> audit = s.admin().audit();
        for (int i = audit.size() - 1; i >= 0; i--) {
            AdminStorage.AuditEntry e = audit.get(i);
            if (match(q, e.actorName(), e.action(), e.target(), e.detail()))
                d.row(String.valueOf(i), Component.literal(date(e.time()) + " · " + e.actorName()), Component.literal(e.action() + " · " + e.target()));
        }
        int idx = parse(selected == null ? "" : selected);
        if (idx < 0 || idx >= audit.size()) {
            d.line("closelook.admin.audit.hint", audit.size());
            return;
        }
        AdminStorage.AuditEntry e = audit.get(idx);
        d.line(Component.literal(date(e.time())));
        d.line("closelook.admin.audit.actor", e.actorName(), e.actor() == null ? "—" : e.actor().toString());
        d.line("closelook.admin.audit.action", e.action());
        d.line("closelook.admin.audit.target", e.target());
        if (!e.detail().isEmpty()) d.line("closelook.admin.audit.detail", e.detail());
    }

    private static void tools(MinecraftServer server, AdminManager.Stores s, Data d, String query, String selected) {
        d.button("export", "closelook.admin.tools.export");
        d.button("report", "closelook.admin.tools.report");
        d.button("duplicates", "closelook.admin.tools.duplicates");
        if (!query.isBlank()) {
            for (AdminManager.Hit h : AdminManager.search(s, query))
                d.row(h.kind().name() + ":" + h.id(), Component.literal(h.title()), Component.translatable("closelook.admin.hit." + h.kind().name().toLowerCase(Locale.ROOT))
                        .append(h.detail().isEmpty() ? "" : " · " + h.detail()));
        } else {
            Path dir = exportsDir(server);
            if (Files.isDirectory(dir)) {
                try (Stream<Path> files = Files.list(dir)) {
                    files.filter(f -> f.getFileName().toString().endsWith(".json") || f.getFileName().toString().endsWith(".txt"))
                            .sorted(Comparator.comparing((Path f) -> f.getFileName().toString()).reversed())
                            .forEach(f -> d.row(FILE_PREFIX + f.getFileName(), Component.literal(f.getFileName().toString()),
                                    Component.translatable("closelook.admin.tools.file_size", size(f))));
                } catch (IOException ignored) {
                    // pasta ilegível: lista vazia
                }
            }
        }
        if ("duplicates".equals(selected)) {
            List<List<Document>> groups = AdminManager.duplicateDocuments(s.documents());
            d.line("closelook.admin.tools.duplicate_docs", groups.size());
            for (List<Document> g : groups) {
                d.line(Component.literal("• " + g.get(0).title() + " ×" + g.size()));
                for (Document x : g) d.line(Component.literal("    " + x.id() + " · " + (x.ownerName() == null ? "—" : x.ownerName())));
            }
            List<LoreObject> lore = AdminManager.duplicateLore(s.lore());
            d.line("closelook.admin.tools.duplicate_lore", lore.size());
            for (LoreObject o : lore) d.line(Component.literal("• " + o.name + " (" + o.id + ")"));
            return;
        }
        if (selected != null && selected.startsWith(FILE_PREFIX)) {
            String name = selected.substring(FILE_PREFIX.length());
            d.line(Component.literal(name));
            d.line("closelook.admin.tools.path", exportsDir(server).resolve(name).toString());
            if (name.endsWith(".json"))
                d.confirm("import", "closelook.admin.tools.import", Component.translatable("closelook.admin.tools.confirm_import", name));
            return;
        }
        int colon = selected == null ? -1 : selected.indexOf(':');
        if (colon > 0) {
            String kind = selected.substring(0, colon), id = selected.substring(colon + 1);
            Tab dest = switch (kind) {
                case "INVESTIGATION" -> Tab.INVESTIGATIONS;
                case "DOCUMENT" -> Tab.DOCUMENTS;
                case "LORE" -> Tab.LORE;
                case "TRUTH" -> Tab.TRUTH;
                default -> null;
            };
            d.line("closelook.admin.tools.hit", selected);
            if (dest != null) d.action("goto", Component.translatable("closelook.admin.tools.goto"), "button", dest.name() + "|" + id, null);
            return;
        }
        d.line("closelook.admin.tools.hint");
        d.line("closelook.admin.tools.path", exportsDir(server).toString());
    }

    private static String size(Path f) {
        try {
            long b = Files.size(f);
            return b < 1024 ? b + " B" : (b / 1024) + " KiB";
        } catch (IOException e) {
            return "?";
        }
    }
}
