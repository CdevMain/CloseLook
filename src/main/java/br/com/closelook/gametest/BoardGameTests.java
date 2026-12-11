package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardResult;
import br.com.closelook.board.BoardRules;
import br.com.closelook.board.BoardStatus;
import br.com.closelook.core.BoardManager;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Fase 4: elementos, notas, itens, layout, relações, grupos, conflitos, persistência e rede do quadro. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class BoardGameTests {
    private static final String EMPTY = "empty";

    private BoardGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private record Fixture(InvestigationStorage s, Investigation inv, Actor owner, Actor editor, Actor reader) {
    }

    private static Fixture fixture() {
        InvestigationStorage s = new InvestigationStorage();
        UUID owner = UUID.randomUUID(), ed = UUID.randomUUID(), rd = UUID.randomUUID();
        Investigation inv = InvestigationManager.create(s, 4, owner, "Dono", "Caso Quadro", "").investigation();
        inv.members().put(ed, new InvestigationMember(ed, "Ed", InvestigationRole.EDITOR, 0L, owner));
        inv.members().put(rd, new InvestigationMember(rd, "Le", InvestigationRole.READER, 0L, owner));
        return new Fixture(s, inv, new Actor(owner, "Dono", false, false), new Actor(ed, "Ed", false, false),
                new Actor(rd, "Le", false, false));
    }

    private static InvestigationElement note(GameTestHelper h, Fixture f, Actor a, float x, float y, String title) {
        BoardResult r = BoardManager.addNote(f.s(), 256, f.inv(), a, x, y, title, "texto", 0xD9A400, null);
        check(h, r.status() == BoardStatus.OK, "nota deveria ser criada, veio " + r.status());
        return r.delta().elements.get(0);
    }

    @GameTest(template = EMPTY)
    public static void boardNotesAndLimits(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement n = note(h, f, f.editor(), 10, 20, "  Pista\u0007 1  ");
        check(h, n.type() == ElementType.NOTE && n.title().equals("Pista 1"), "título saneado");
        check(h, n.width() == BoardRules.NOTE_W && n.height() == BoardRules.NOTE_H, "tamanho padrão de nota");
        check(h, f.inv().elements().containsKey(n.id()), "nota persistida na investigação");
        String longText = "x".repeat(BoardRules.MAX_NOTE_TEXT + 50);
        BoardResult big = BoardManager.addNote(f.s(), 256, f.inv(), f.owner(), 0, 0, "t", longText, 0xFFFFFFFF, null);
        check(h, BoardRules.noteText(big.delta().elements.get(0)).length() == BoardRules.MAX_NOTE_TEXT, "texto cortado no limite");
        check(h, BoardRules.noteColor(big.delta().elements.get(0)) == 0xFFFFFF, "cor normalizada para RGB");

        check(h, BoardManager.addNote(f.s(), 256, f.inv(), f.reader(), 0, 0, "x", "", 0, null).status()
                == BoardStatus.NO_PERMISSION, "leitor não cria notas");
        f.inv().members().get(f.editor().id()).revoke(InvestigationPermission.CREATE_NOTES);
        check(h, BoardManager.addNote(f.s(), 256, f.inv(), f.editor(), 0, 0, "x", "", 0, null).status()
                == BoardStatus.NO_PERMISSION, "permissão de notas retirada individualmente");
        check(h, BoardManager.addNote(f.s(), 3, f.inv(), f.owner(), 0, 0, "x", "", 0, null).status() == BoardStatus.OK,
                "terceiro elemento dentro do limite 3");
        check(h, BoardManager.addNote(f.s(), 3, f.inv(), f.owner(), 0, 0, "x", "", 0, null).status()
                == BoardStatus.LIMIT_REACHED, "limite de elementos por investigação");
        check(h, BoardManager.addNote(f.s(), 256, f.inv(), f.owner(), 0, 0, "x", "", 0, UUID.randomUUID()).status()
                == BoardStatus.NOT_FOUND, "nota vinculada a elemento inexistente é recusada");
        InvestigationElement linked = BoardManager.addNote(f.s(), 256, f.inv(), f.owner(), 0, 0, "v", "", 0, n.id())
                .delta().elements.get(0);
        check(h, n.id().equals(BoardRules.linked(linked)), "nota vinculada guarda o elemento");
        f.inv().setLocked(true);
        check(h, BoardManager.addNote(f.s(), 256, f.inv(), f.owner(), 0, 0, "x", "", 0, null).status()
                == BoardStatus.NO_PERMISSION, "investigação bloqueada não aceita alterações");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardLayoutClampAndHistory(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement n = note(h, f, f.owner(), 0, 0, "Mover");
        int historyBefore = f.inv().history().size();
        long revBefore = f.inv().revision();
        BoardResult m = BoardManager.move(f.s(), f.inv(), f.editor(), n.id(), 99999f, Float.NaN);
        check(h, m.status() == BoardStatus.OK, "editor move elementos");
        check(h, n.x() == BoardRules.COORD_LIMIT && n.y() == 0f, "posição limitada e NaN descartado");
        check(h, m.delta().elements.size() == 1 && m.delta().elements.get(0).id().equals(n.id()), "delta só com o elemento movido");
        BoardManager.transform(f.s(), f.inv(), f.editor(), n.id(), 5f, 5000f, 270f, 10f);
        check(h, n.width() == BoardRules.MIN_SIZE && n.height() == BoardRules.MAX_SIZE, "dimensão limitada");
        check(h, n.rotation() == -90f, "rotação normalizada");
        check(h, n.scale() == BoardRules.MAX_SCALE, "escala limitada");
        check(h, f.inv().revision() == revBefore + 2, "revisão aumenta a cada alteração de layout");
        check(h, f.inv().history().size() == historyBefore, "mover e redimensionar não poluem o histórico");
        check(h, BoardManager.move(f.s(), f.inv(), f.reader(), n.id(), 1, 1).status() == BoardStatus.NO_PERMISSION,
                "leitor não move");
        check(h, BoardManager.move(f.s(), f.inv(), f.owner(), UUID.randomUUID(), 1, 1).status() == BoardStatus.NOT_FOUND,
                "elemento inexistente");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardRelationsAndRemoval(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement a = note(h, f, f.owner(), 0, 0, "A");
        InvestigationElement b = note(h, f, f.owner(), 200, 0, "B");
        InvestigationElement linked = BoardManager.addNote(f.s(), 256, f.inv(), f.owner(), 0, 100, "Sobre A", "", 0, a.id())
                .delta().elements.get(0);
        check(h, BoardManager.addRelation(f.s(), 256, f.inv(), f.owner(), a.id(), a.id(), 0, "", "", "").status()
                == BoardStatus.INVALID, "relação de um elemento com ele mesmo é inválida");
        check(h, BoardManager.addRelation(f.s(), 256, f.inv(), f.reader(), a.id(), b.id(), 0, "", "", "").status()
                == BoardStatus.NO_PERMISSION, "leitor não cria relações");
        BoardResult r = BoardManager.addRelation(f.s(), 256, f.inv(), f.editor(), a.id(), b.id(), 0x123456, "suspeito",
                "viu", "Testemunha viu B");
        check(h, r.status() == BoardStatus.OK, "editor cria relação");
        UUID rel = r.delta().relations.get(0).id();
        check(h, f.inv().relations().get(rel).relationType().equals("suspeito"), "tipo de relação guardado");
        // A relação independe da posição.
        BoardManager.move(f.s(), f.inv(), f.owner(), a.id(), 5000, 5000);
        check(h, f.inv().relations().containsKey(rel), "mover não afeta relações");
        check(h, BoardManager.editRelation(f.s(), f.inv(), f.editor(), rel, 0xFF0000, "álibi", "conferido", "").status()
                == BoardStatus.OK && f.inv().relations().get(rel).color() == 0xFF0000, "relação editada");

        f.inv().members().get(f.editor().id()).revoke(InvestigationPermission.EDIT_ELEMENTS);
        check(h, BoardManager.remove(f.s(), f.inv(), f.editor(), a.id()).status() == BoardStatus.NO_PERMISSION,
                "sem EDIT_ELEMENTS não remove");
        BoardResult rm = BoardManager.remove(f.s(), f.inv(), f.owner(), a.id());
        check(h, rm.status() == BoardStatus.OK && !f.inv().elements().containsKey(a.id()), "elemento removido");
        check(h, !f.inv().relations().containsKey(rel) && rm.delta().removedRelations.contains(rel),
                "relações do elemento removidas e informadas no delta");
        check(h, BoardRules.linked(linked) == null && rm.delta().elements.contains(linked),
                "nota vinculada perde o vínculo e vai no delta");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardGroups(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement a = note(h, f, f.owner(), 0, 0, "A");
        InvestigationElement b = note(h, f, f.owner(), 0, 0, "B");
        check(h, BoardManager.createGroup(f.s(), f.inv(), f.editor(), "   ", 0, null).status() == BoardStatus.INVALID,
                "grupo sem nome é recusado");
        check(h, BoardManager.createGroup(f.s(), f.inv(), f.reader(), "Suspeitos", 0, null).status() == BoardStatus.NO_PERMISSION,
                "leitor não cria grupos");
        BoardResult g = BoardManager.createGroup(f.s(), f.inv(), f.editor(), "Suspeitos", 0xAA0000, a.id());
        check(h, g.status() == BoardStatus.OK, "grupo criado");
        UUID gid = g.delta().groups.get(0).id();
        check(h, gid.equals(a.groupId()) && g.delta().elements.contains(a), "primeiro elemento já entra no grupo");
        check(h, BoardManager.setGroup(f.s(), f.inv(), f.editor(), b.id(), gid).status() == BoardStatus.OK && gid.equals(b.groupId()),
                "elemento colocado no grupo");
        check(h, BoardManager.setGroup(f.s(), f.inv(), f.editor(), b.id(), UUID.randomUUID()).status() == BoardStatus.NOT_FOUND,
                "grupo inexistente");
        check(h, BoardManager.editGroup(f.s(), f.inv(), f.editor(), gid, "Principais", 0x00AA00).status() == BoardStatus.OK
                && f.inv().groups().get(gid).name().equals("Principais"), "grupo renomeado");
        BoardResult del = BoardManager.removeGroup(f.s(), f.inv(), f.owner(), gid);
        check(h, del.status() == BoardStatus.OK && !f.inv().groups().containsKey(gid), "grupo excluído");
        check(h, a.groupId() == null && b.groupId() == null && f.inv().elements().size() == 2,
                "elementos continuam no quadro sem grupo");
        check(h, del.delta().elements.size() == 2, "delta informa os elementos desagrupados");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardEditConflict(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement n = note(h, f, f.owner(), 0, 0, "Original");
        int v = n.version();
        check(h, BoardManager.edit(f.s(), f.inv(), f.editor(), n.id(), v, "Editado A", "texto A", 0x3F7F3A, "pistas").status()
                == BoardStatus.OK, "primeira edição passa");
        check(h, n.version() == v + 1 && n.category().equals("pistas") && BoardRules.noteText(n).equals("texto A"),
                "conteúdo, categoria e versão atualizados");
        check(h, BoardManager.edit(f.s(), f.inv(), f.owner(), n.id(), v, "Editado B", "texto B", 0, "").status()
                == BoardStatus.CONFLICT, "edição baseada em versão antiga é recusada");
        check(h, n.title().equals("Editado A"), "edição alheia não foi sobrescrita");
        check(h, BoardManager.edit(f.s(), f.inv(), f.reader(), n.id(), n.version(), "x", "", 0, "").status()
                == BoardStatus.NO_PERMISSION, "leitor não edita");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardItemsAndPersistence(GameTestHelper h) {
        Fixture f = fixture();
        BoardResult dia = BoardManager.addItem(f.s(), 256, f.inv(), f.editor(), 5, 5, new ItemStack(Items.DIAMOND, 5));
        check(h, dia.status() == BoardStatus.OK, "editor adiciona item");
        InvestigationElement item = dia.delta().elements.get(0);
        check(h, item.type() == ElementType.ITEM, "diamante é item");
        ItemStack back = ItemStack.of(item.data().getCompound(BoardRules.ITEM));
        check(h, back.is(Items.DIAMOND) && back.getCount() == 5, "id e quantidade preservados");
        InvestigationElement block = BoardManager.addItem(f.s(), 256, f.inv(), f.owner(), 0, 0, new ItemStack(Items.STONE))
                .delta().elements.get(0);
        check(h, block.type() == ElementType.BLOCK, "pedra é bloco");
        ItemStack heavy = new ItemStack(Items.PAPER);
        heavy.getOrCreateTag().putString("blob", "y".repeat(BoardRules.MAX_ITEM_TAG_BYTES * 2));
        InvestigationElement trimmed = BoardManager.addItem(f.s(), 256, f.inv(), f.owner(), 0, 0, heavy).delta().elements.get(0);
        check(h, trimmed.data().getBoolean(BoardRules.ITEM_TRIMMED)
                && !ItemStack.of(trimmed.data().getCompound(BoardRules.ITEM)).hasTag(), "NBT grande não é guardado");
        check(h, BoardManager.addItem(f.s(), 256, f.inv(), f.reader(), 0, 0, new ItemStack(Items.DIAMOND)).status()
                == BoardStatus.NO_PERMISSION, "leitor não adiciona itens");
        check(h, BoardManager.addItem(f.s(), 256, f.inv(), f.owner(), 0, 0, ItemStack.EMPTY).status() == BoardStatus.INVALID,
                "item vazio é recusado");

        InvestigationElement n = note(h, f, f.owner(), 1, 2, "Persistente");
        BoardManager.transform(f.s(), f.inv(), f.owner(), n.id(), 200, 150, 15, 1.5f);
        BoardManager.edit(f.s(), f.inv(), f.owner(), n.id(), n.version(), "Persistente", "conteúdo", 0x2F5F9E, "cat");
        UUID gid = BoardManager.createGroup(f.s(), f.inv(), f.owner(), "G", 0x7A3F8F, n.id()).delta().groups.get(0).id();
        UUID rel = BoardManager.addRelation(f.s(), 256, f.inv(), f.owner(), n.id(), item.id(), 0xB0322A, "t", "l", "d")
                .delta().relations.get(0).id();
        InvestigationStorage loaded = InvestigationStorage.load(f.s().save(new CompoundTag()));
        Investigation li = loaded.get(f.inv().id());
        InvestigationElement ln = li.elements().get(n.id());
        check(h, ln != null && ln.width() == 200 && ln.height() == 150 && ln.rotation() == 15 && ln.scale() == 1.5f,
                "layout persistido");
        check(h, BoardRules.noteText(ln).equals("conteúdo") && ln.category().equals("cat") && ln.version() == n.version(),
                "conteúdo, categoria e versão persistidos");
        check(h, gid.equals(ln.groupId()) && li.groups().containsKey(gid), "grupo persistido");
        check(h, li.relations().containsKey(rel), "relação persistida");
        check(h, ItemStack.of(li.elements().get(item.id()).data().getCompound(BoardRules.ITEM)).getCount() == 5,
                "item persistido");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardDeltaNetworkRoundTrip(GameTestHelper h) {
        Fixture f = fixture();
        InvestigationElement a = note(h, f, f.owner(), 0, 0, "A");
        InvestigationElement b = note(h, f, f.owner(), 0, 0, "B");
        BoardDelta d = new BoardDelta();
        d.elements.add(a);
        d.removedElements.add(b.id());
        d.relations.add(BoardManager.addRelation(f.s(), 256, f.inv(), f.owner(), a.id(), b.id(), 1, "t", "l", "d").delta().relations.get(0));
        d.groups.add(BoardManager.createGroup(f.s(), f.inv(), f.owner(), "G", 2, null).delta().groups.get(0));
        d.removedRelations.add(UUID.randomUUID());
        d.removedGroups.add(UUID.randomUUID());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        d.write(buf);
        BoardDelta r = BoardDelta.read(buf);
        check(h, r.elements.size() == 1 && r.elements.get(0).id().equals(a.id()) && r.elements.get(0).title().equals("A"),
                "elementos atravessam a rede");
        check(h, r.removedElements.equals(d.removedElements) && r.removedRelations.equals(d.removedRelations)
                && r.removedGroups.equals(d.removedGroups), "remoções atravessam a rede");
        check(h, r.relations.get(0).label().equals("l") && r.groups.get(0).name().equals("G"), "relações e grupos atravessam a rede");
        check(h, buf.readableBytes() == 0, "nada sobrando no buffer");
        h.succeed();
    }
}
