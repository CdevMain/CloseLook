package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.block.BoardFill;
import br.com.closelook.block.BoardPart;
import br.com.closelook.block.DeskPart;
import br.com.closelook.block.InvestigationBoard2x2Block;
import br.com.closelook.block.InvestigationBoardBlock;
import br.com.closelook.block.InvestigationBoardBlockEntity;
import br.com.closelook.block.InvestigationDeskBlock;
import br.com.closelook.block.InvestigationDeskBlockEntity;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.investigation.ElementType;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.registry.ModBlocks;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * Testes automatizados executados em servidor Forge real ({@code gradlew runGameTestServer}).
 */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class CloseLookGameTests {
    private static final String EMPTY = "empty";

    private CloseLookGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    @GameTest(template = EMPTY)
    public static void investigationLimitAndOverride(GameTestHelper h) {
        InvestigationStorage s = new InvestigationStorage();
        UUID p = UUID.randomUUID();
        for (int i = 0; i < 4; i++) {
            check(h, InvestigationManager.create(s, 4, p, "Ana", "Caso " + i, "").status() == InvestigationManager.CreateStatus.CREATED,
                    "criação " + i + " deveria passar");
        }
        check(h, InvestigationManager.create(s, 4, p, "Ana", "Caso 5", "").status() == InvestigationManager.CreateStatus.LIMIT_REACHED,
                "quinta investigação deveria ser bloqueada pelo limite padrão 4");
        s.player(p).setLimitOverride(5);
        check(h, InvestigationManager.create(s, 4, p, "Ana", "Caso 5", "").status() == InvestigationManager.CreateStatus.CREATED,
                "limite individual 5 deveria liberar a quinta");
        UUID other = UUID.randomUUID();
        check(h, InvestigationManager.create(s, 4, other, "Bia", "Outro", "").status() == InvestigationManager.CreateStatus.CREATED,
                "limite é por jogador");
        check(h, s.ownedBy(p).size() == 5 && s.ownedBy(other).size() == 1, "contagem por proprietário incorreta");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void investigationNameSanitized(GameTestHelper h) {
        InvestigationStorage s = new InvestigationStorage();
        UUID p = UUID.randomUUID();
        check(h, InvestigationManager.create(s, 4, p, "Ana", "   ", "x").status() == InvestigationManager.CreateStatus.INVALID_NAME,
                "nome vazio deveria ser rejeitado");
        Investigation inv = InvestigationManager.create(s, 4, p, "Ana", "  " + "a".repeat(80) + "  ", "d").investigation();
        check(h, inv != null && inv.name().length() == Investigation.MAX_NAME, "nome deveria ser cortado em " + Investigation.MAX_NAME);
        check(h, inv.history().size() == 1, "criação deveria entrar no histórico");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void rolePermissions(GameTestHelper h) {
        UUID owner = UUID.randomUUID(), admin = UUID.randomUUID(), editor = UUID.randomUUID(), reader = UUID.randomUUID(),
                stranger = UUID.randomUUID();
        Investigation inv = new Investigation(UUID.randomUUID(), "Caso", "", owner, "Dono", 0L);
        inv.members().put(admin, new InvestigationMember(admin, "Adm", InvestigationRole.ADMIN, 0L, owner));
        inv.members().put(editor, new InvestigationMember(editor, "Ed", InvestigationRole.EDITOR, 0L, owner));
        inv.members().put(reader, new InvestigationMember(reader, "Le", InvestigationRole.READER, 0L, owner));

        check(h, PermissionManager.has(inv, owner, false, false, InvestigationPermission.TRANSFER_OWNERSHIP), "dono tem controle total");
        check(h, PermissionManager.has(inv, editor, false, false, InvestigationPermission.CREATE_RELATIONS), "editor cria relações");
        check(h, !PermissionManager.has(inv, editor, false, false, InvestigationPermission.MANAGE_MEMBERS), "editor não gerencia participantes");
        check(h, PermissionManager.has(inv, reader, false, false, InvestigationPermission.VIEW), "leitor visualiza");
        check(h, !PermissionManager.has(inv, reader, false, false, InvestigationPermission.ADD_ELEMENTS), "leitor não altera");
        check(h, !PermissionManager.has(inv, stranger, false, false, InvestigationPermission.VIEW), "estranho não acessa");
        check(h, PermissionManager.has(inv, stranger, true, false, InvestigationPermission.VIEW), "administração do servidor acessa");

        InvestigationMember adm = inv.members().get(admin);
        check(h, !PermissionManager.has(inv, admin, false, false, InvestigationPermission.INVITE), "admin só convida quando autorizado");
        check(h, adm.grant(InvestigationPermission.INVITE), "conceder INVITE deveria funcionar");
        check(h, PermissionManager.has(inv, admin, false, false, InvestigationPermission.INVITE), "admin autorizado convida");
        check(h, !adm.grant(InvestigationPermission.TRANSFER_OWNERSHIP), "permissão exclusiva do dono não pode ser concedida");
        check(h, !PermissionManager.has(inv, admin, false, false, InvestigationPermission.DELETE_ARCHIVE), "admin não exclui");

        InvestigationMember ed = inv.members().get(editor);
        ed.revoke(InvestigationPermission.MOVE_ELEMENTS);
        check(h, !PermissionManager.has(inv, editor, false, false, InvestigationPermission.MOVE_ELEMENTS), "revogação individual");
        check(h, PermissionManager.has(inv, editor, false, false, InvestigationPermission.ADD_ELEMENTS), "demais permissões mantidas");

        check(h, !PermissionManager.has(inv, editor, false, true, InvestigationPermission.ADD_ELEMENTS), "jogador com edição bloqueada");
        check(h, PermissionManager.has(inv, editor, false, true, InvestigationPermission.VIEW), "edição bloqueada ainda lê");
        inv.setLocked(true);
        check(h, !PermissionManager.has(inv, owner, false, false, InvestigationPermission.ADD_ELEMENTS), "investigação bloqueada");
        check(h, PermissionManager.has(inv, owner, false, false, InvestigationPermission.VIEW), "bloqueada ainda pode ser lida");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void storageRoundTrip(GameTestHelper h) {
        InvestigationStorage s = new InvestigationStorage();
        UUID owner = UUID.randomUUID(), member = UUID.randomUUID();
        Investigation inv = InvestigationManager.create(s, 4, owner, "Dono", "Caso do Felipe", "Descrição").investigation();
        InvestigationMember m = new InvestigationMember(member, "Bia", InvestigationRole.EDITOR, 5L, owner);
        m.revoke(InvestigationPermission.MOVE_ELEMENTS);
        inv.members().put(member, m);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        inv.elements().put(a, new InvestigationElement(a, ElementType.NOTE, "Nota", 10, 20, 64, 40, new CompoundTag(), owner, 1L));
        inv.elements().put(b, new InvestigationElement(b, ElementType.PHOTO, "Foto", 90, 20, 64, 64, new CompoundTag(), owner, 2L));
        UUID rel = UUID.randomUUID();
        inv.relations().put(rel, new InvestigationRelation(rel, a, b, 0xFFB0322A, "suspeita", "viu", "desc"));
        s.player(owner).setLimitOverride(7);

        InvestigationStorage loaded = InvestigationStorage.load(s.save(new CompoundTag()));
        Investigation l = loaded.get(inv.id());
        check(h, l != null, "investigação deveria ser recarregada");
        check(h, l.name().equals("Caso do Felipe") && l.description().equals("Descrição"), "nome/descrição");
        check(h, l.owner().equals(owner) && l.revision() == inv.revision(), "dono/revisão");
        check(h, l.elements().size() == 2 && l.elements().get(a).x() == 10f, "elementos e posições");
        check(h, l.relations().get(rel).label().equals("viu"), "relações");
        InvestigationMember lm = l.members().get(member);
        check(h, lm != null && lm.role() == InvestigationRole.EDITOR && lm.revoked().contains(InvestigationPermission.MOVE_ELEMENTS),
                "participantes e permissões individuais");
        check(h, loaded.player(owner).limitOverride() == 7, "limite individual persistido");
        check(h, l.removeElement(a) && l.relations().isEmpty(), "remover elemento remove relações ligadas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void boardMultiblockAndFill(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        InvestigationBoard2x2Block block = ModBlocks.INVESTIGATION_BOARD.get();
        BlockPos origin = h.absolutePos(new BlockPos(3, 1, 2));
        Direction facing = Direction.NORTH;
        for (BoardPart part : block.size().parts) {
            BlockState st = block.defaultBlockState().setValue(InvestigationBoardBlock.FACING, facing)
                    .setValue(InvestigationBoard2x2Block.PART, part);
            level.setBlock(block.posOf(origin, facing, part), st, Block.UPDATE_ALL);
        }
        check(h, level.getBlockEntity(origin) instanceof InvestigationBoardBlockEntity, "origem deveria ter block entity");
        check(h, level.getBlockEntity(block.posOf(origin, facing, BoardPart.TOP_RIGHT)) == null, "outras partes sem block entity");

        InvestigationStorage storage = InvestigationStorage.get(level.getServer());
        Investigation inv = InvestigationManager.create(storage, 1000, UUID.randomUUID(), "Teste", "Quadro", "").investigation();
        InvestigationBoardBlockEntity be = (InvestigationBoardBlockEntity) level.getBlockEntity(origin);
        be.setInvestigationId(inv.id());
        be.refreshFill();
        check(h, level.getBlockState(origin).getValue(InvestigationBoardBlock.FILL) == BoardFill.EMPTY, "sem elementos: vazio");
        for (int i = 0; i < BoardFill.FULL_THRESHOLD; i++) {
            UUID e = UUID.randomUUID();
            inv.elements().put(e, new InvestigationElement(e, ElementType.NOTE, "n" + i, i * 10, 0, 40, 30, null, null, 0L));
        }
        be.refreshFill();
        for (BoardPart part : block.size().parts) {
            check(h, level.getBlockState(block.posOf(origin, facing, part)).getValue(InvestigationBoardBlock.FILL) == BoardFill.FULL,
                    "todas as partes deveriam mostrar preenchido");
        }
        level.destroyBlock(block.posOf(origin, facing, BoardPart.TOP_RIGHT), false);
        for (BoardPart part : block.size().parts) {
            check(h, level.getBlockState(block.posOf(origin, facing, part)).isAir(), "quebrar uma parte remove o quadro inteiro");
        }
        check(h, storage.get(inv.id()) != null, "quebrar o quadro não apaga a investigação");
        storage.remove(inv.id());
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void deskMultiblock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        InvestigationDeskBlock block = ModBlocks.INVESTIGATION_DESK.get();
        BlockPos main = h.absolutePos(new BlockPos(2, 1, 2));
        BlockState ms = block.defaultBlockState().setValue(InvestigationDeskBlock.FACING, Direction.SOUTH)
                .setValue(InvestigationDeskBlock.PART, DeskPart.MAIN);
        level.setBlock(main, ms, Block.UPDATE_ALL);
        BlockPos side = InvestigationDeskBlock.partnerPos(main, ms);
        level.setBlock(side, ms.setValue(InvestigationDeskBlock.PART, DeskPart.SIDE), Block.UPDATE_ALL);
        check(h, level.getBlockEntity(main) instanceof InvestigationDeskBlockEntity, "metade principal tem block entity");
        check(h, InvestigationDeskBlock.mainPos(side, level.getBlockState(side)).equals(main), "SIDE aponta para MAIN");
        level.destroyBlock(side, false);
        check(h, level.getBlockState(main).isAir(), "quebrar uma metade remove a mesa");
        h.succeed();
    }
}
