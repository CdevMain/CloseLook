package br.com.closelook.core;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.character.CharAccess;
import br.com.closelook.character.CharResult;
import br.com.closelook.character.CharacterLink;
import br.com.closelook.character.CharacterSheet;
import br.com.closelook.character.CharacterStorage;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.item.CharacterSheetItem;
import br.com.closelook.network.DocContext;
import br.com.closelook.network.NetworkHandler;
import br.com.closelook.network.dto.CharacterView;
import br.com.closelook.network.packets.S2CCharacterGone;
import br.com.closelook.network.packets.S2CCharacterView;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Rede das fichas: envio a quem tem acesso, telas abertas e propagação de alterações. */
public final class CharacterService {
    private record Viewing(UUID sheet, DocContext context) {
    }

    private static final Map<UUID, Viewing> VIEWERS = new ConcurrentHashMap<>();

    private CharacterService() {
    }

    public static void untrack(UUID player) {
        VIEWERS.remove(player);
    }

    public static void clear() {
        VIEWERS.clear();
    }

    public static boolean open(ServerPlayer player, DocContext ctx, CharacterView.Mode mode) {
        CharAccess acc = CharacterAccess.resolve(player, ctx);
        if (!acc.read()) {
            if (mode != CharacterView.Mode.PREVIEW) InvestigationAccess.deny(player);
            return false;
        }
        if (ctx.kind() == DocContext.Kind.ITEM) CharacterSheetItem.bind(DocumentAccess.stackAt(player, ctx.slot()), acc.sheet());
        if (mode != CharacterView.Mode.PREVIEW) VIEWERS.put(player.getUUID(), new Viewing(acc.sheet().id, ctx));
        NetworkHandler.sendTo(player, new S2CCharacterView(view(player.server, acc, ctx, mode)));
        return true;
    }

    public static CharacterView view(MinecraftServer server, CharAccess acc, DocContext ctx, CharacterView.Mode mode) {
        CharacterSheet c = acc.sheet();
        CharacterStorage chars = CharacterStorage.get(server);
        DocumentStorage docs = DocumentStorage.get(server);
        Investigation inv = ctx.kind() == DocContext.Kind.BOARD ? InvestigationStorage.get(server).get(ctx.investigationId()) : null;
        List<CharacterView.Link> relations = new ArrayList<>();
        for (CharacterLink l : c.relations) {
            CharacterSheet t = chars.get(l.target());
            relations.add(new CharacterView.Link(l.target(), t != null ? t.name : l.title(), l.label(), t != null,
                    elementFor(inv, l.target(), true)));
        }
        List<CharacterView.Link> documents = new ArrayList<>();
        for (CharacterLink l : c.documents) {
            var e = docs.entry(l.target());
            documents.add(new CharacterView.Link(l.target(), e != null ? e.title() : l.title(), e != null ? e.type().name() : l.label(),
                    e != null, elementFor(inv, l.target(), false)));
        }
        return new CharacterView(c.id, c.fields(), c.ownerName == null ? "" : c.ownerName, c.revision, c.modifiedAt, acc.edit(),
                ctx, relations, documents, mode);
    }

    private static UUID elementFor(Investigation inv, UUID target, boolean character) {
        if (inv == null) return null;
        for (InvestigationElement e : inv.elements().values()) {
            UUID ref = character ? BoardRules.characterId(e) : BoardRules.documentId(e);
            if (target.equals(ref)) return e.id();
        }
        return null;
    }

    /** Propaga: quadros, telas abertas (fechando a de quem perdeu acesso) e cache dos itens online. */
    public static void changed(MinecraftServer server, CharacterSheet c, UUID actor) {
        for (Map.Entry<UUID, BoardDelta> e : BoardManager.syncCharacter(InvestigationStorage.get(server), c).entrySet())
            InvestigationSync.boardChanged(server, e.getKey(), e.getValue(), actor);
        for (Map.Entry<UUID, Viewing> e : new ArrayList<>(VIEWERS.entrySet())) {
            if (!e.getValue().sheet().equals(c.id)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) {
                VIEWERS.remove(e.getKey());
                continue;
            }
            CharAccess acc = CharacterAccess.resolve(player, e.getValue().context());
            if (!acc.read() || !acc.sheet().id.equals(c.id)) {
                VIEWERS.remove(e.getKey());
                NetworkHandler.sendTo(player, new S2CCharacterGone(c.id));
                continue;
            }
            NetworkHandler.sendTo(player, new S2CCharacterView(view(server, acc, e.getValue().context(), CharacterView.Mode.REFRESH)));
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (c.id.equals(CharacterSheetItem.sheetId(s))) CharacterSheetItem.bind(s, c);
            }
        }
    }

    public static void reply(ServerPlayer player, DocContext ctx, CharResult r) {
        if (r.ok()) {
            changed(player.server, r.sheet(), player.getUUID());
            return;
        }
        player.displayClientMessage(Component.translatable(r.status().translationKey()), true);
        CharAccess acc = CharacterAccess.resolve(player, ctx);
        if (acc.read())
            NetworkHandler.sendTo(player, new S2CCharacterView(view(player.server, acc, ctx, CharacterView.Mode.REFRESH)));
    }

    public static void status(ServerPlayer player, BoardStatus s) {
        player.displayClientMessage(Component.translatable(s.translationKey()), true);
    }
}
