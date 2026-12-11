package br.com.closelook.gametest;

import br.com.closelook.CloseLook;
import br.com.closelook.core.InvestigationManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.PermissionManager;
import br.com.closelook.core.SharingManager;
import br.com.closelook.core.SharingManager.Actor;
import br.com.closelook.core.SharingManager.Rules;
import br.com.closelook.investigation.Investigation;
import br.com.closelook.sharing.InvestigationMember;
import br.com.closelook.sharing.InvestigationPermission;
import br.com.closelook.sharing.InvestigationRole;
import br.com.closelook.sharing.Invitation;
import br.com.closelook.sharing.SharingResult;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.UUID;

import static br.com.closelook.sharing.InvestigationPermission.*;

/** Fase 3: convites, aceitação, recusa, revogação, papéis, permissões e transferência de propriedade. */
@GameTestHolder(CloseLook.MODID)
@PrefixGameTestTemplate(false)
public final class SharingGameTests {
    private static final String EMPTY = "empty";
    private static final Rules OPEN = new Rules(true, true);

    private SharingGameTests() {
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static Actor actor(UUID id, String name) {
        return new Actor(id, name, false, false);
    }

    private record Fixture(InvestigationStorage storage, Investigation inv, UUID owner) {
    }

    private static Fixture fixture() {
        InvestigationStorage s = new InvestigationStorage();
        UUID owner = UUID.randomUUID();
        Investigation inv = InvestigationManager.create(s, 4, owner, "Dono", "Caso Lima", "").investigation();
        return new Fixture(s, inv, owner);
    }

    private static Invitation invite(GameTestHelper h, Fixture f, Actor by, UUID target, String name, InvestigationRole role,
                                     EnumSet<InvestigationPermission> perms) {
        SharingManager.InviteOutcome out = SharingManager.invite(f.storage(), OPEN, f.inv(), by, target, name, role, perms);
        check(h, out.result() == SharingResult.OK, "convite para " + name + " deveria passar, veio " + out.result());
        return out.invitation();
    }

    @GameTest(template = EMPTY)
    public static void inviteAcceptFlow(GameTestHelper h) {
        Fixture f = fixture();
        Actor owner = actor(f.owner(), "Dono");
        UUID bia = UUID.randomUUID();
        EnumSet<InvestigationPermission> perms = EnumSet.copyOf(InvestigationRole.EDITOR.defaults());
        perms.add(INVITE);
        perms.remove(MOVE_ELEMENTS);
        Invitation inv = invite(h, f, owner, bia, "Bia", InvestigationRole.EDITOR, perms);

        check(h, !f.inv().hasAccess(bia), "convite pendente não dá acesso");
        check(h, f.storage().invitationsFor(bia).size() == 1, "convidada deveria ver o convite");
        check(h, f.storage().sharedWith(bia).isEmpty(), "antes de aceitar não aparece em compartilhadas");

        check(h, SharingManager.accept(f.storage(), OPEN, inv.id(), UUID.randomUUID(), "Intrusa") == SharingResult.NOT_INVITEE,
                "outro jogador não pode aceitar o convite");
        check(h, SharingManager.accept(f.storage(), OPEN, inv.id(), bia, "Bia") == SharingResult.OK, "aceite deveria passar");
        check(h, f.storage().invitationsFor(bia).isEmpty(), "convite deveria sair da lista ao aceitar");
        check(h, f.storage().sharedWith(bia).contains(f.inv()), "aceita, a investigação aparece em compartilhadas");
        InvestigationMember m = f.inv().members().get(bia);
        check(h, m != null && m.role() == InvestigationRole.EDITOR, "participante com papel do convite");
        check(h, PermissionManager.has(f.inv(), bia, false, false, INVITE), "permissão extra do convite aplicada");
        check(h, !PermissionManager.has(f.inv(), bia, false, false, MOVE_ELEMENTS), "permissão retirada no convite aplicada");
        check(h, PermissionManager.has(f.inv(), bia, false, false, CREATE_NOTES), "demais permissões do papel mantidas");
        check(h, SharingManager.accept(f.storage(), OPEN, inv.id(), bia, "Bia") == SharingResult.NOT_FOUND,
                "convite já usado não pode ser aceito de novo");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void inviteRules(GameTestHelper h) {
        Fixture f = fixture();
        Actor owner = actor(f.owner(), "Dono");
        UUID bia = UUID.randomUUID(), caio = UUID.randomUUID(), duda = UUID.randomUUID();
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), owner, f.owner(), "Dono", InvestigationRole.READER, null).result()
                == SharingResult.SELF, "não convida a si mesmo");
        invite(h, f, owner, bia, "Bia", InvestigationRole.READER, null);
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), owner, bia, "Bia", InvestigationRole.READER, null).result()
                == SharingResult.ALREADY_INVITED, "convite duplicado recusado");
        check(h, SharingManager.invite(f.storage(), new Rules(true, false), f.inv(), owner, caio, "Caio", InvestigationRole.READER, null)
                .result() == SharingResult.DISABLED, "convites desativados na configuração");
        check(h, SharingManager.invite(f.storage(), new Rules(true, false), f.inv(), new Actor(UUID.randomUUID(), "DM", true, false),
                caio, "Caio", InvestigationRole.READER, null).result() == SharingResult.OK,
                "com convites desativados, a administração do servidor ainda adiciona");
        check(h, SharingManager.invite(f.storage(), new Rules(false, true), f.inv(), owner, duda, "Duda", InvestigationRole.READER, null)
                .result() == SharingResult.DISABLED, "compartilhamento desativado bloqueia convites");

        // Leitor sem INVITE não convida.
        Invitation forBia = f.storage().invitationsFor(bia).get(0);
        SharingManager.accept(f.storage(), OPEN, forBia.id(), bia, "Bia");
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), actor(bia, "Bia"), duda, "Duda", InvestigationRole.READER, null)
                .result() == SharingResult.NO_PERMISSION, "leitor sem autorização não convida");

        // Editor autorizado a convidar: não convida administradores nem concede o que não tem.
        f.inv().members().get(bia).setRole(InvestigationRole.EDITOR);
        f.inv().members().get(bia).grant(INVITE);
        Actor biaActor = actor(bia, "Bia");
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), biaActor, duda, "Duda", InvestigationRole.ADMIN, null).result()
                == SharingResult.ROLE_NOT_ALLOWED, "editor não convida administrador");
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), biaActor, duda, "Duda", InvestigationRole.EDITOR,
                EnumSet.of(VIEW, MANAGE_DOCUMENTS)).result() == SharingResult.PERMISSION_NOT_ALLOWED,
                "não concede permissão que não possui");
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), owner, duda, "Duda", InvestigationRole.EDITOR,
                EnumSet.of(VIEW, TRANSFER_OWNERSHIP)).result() == SharingResult.PERMISSION_NOT_ALLOWED,
                "permissão do proprietário nunca vai em convite");
        Invitation byBia = invite(h, f, biaActor, duda, "Duda", InvestigationRole.EDITOR, null);

        // Recusa e cancelamento.
        check(h, SharingManager.decline(f.storage(), byBia.id(), duda, "Duda") == SharingResult.OK, "recusa deveria passar");
        check(h, !f.inv().hasAccess(duda) && f.storage().invitationsFor(duda).isEmpty(),
                "recusar não dá acesso e encerra o convite");
        UUID eva = UUID.randomUUID();
        Invitation forEva = invite(h, f, biaActor, eva, "Eva", InvestigationRole.READER, null);
        check(h, SharingManager.cancel(f.storage(), forEva.id(), actor(caio, "Caio")) == SharingResult.NO_PERMISSION,
                "quem não convidou nem gerencia não cancela");
        check(h, SharingManager.cancel(f.storage(), forEva.id(), biaActor) == SharingResult.OK, "quem convidou cancela");
        check(h, f.storage().invitationsFor(eva).isEmpty(), "convite cancelado some");

        // Investigação bloqueada: nada além de visualizar.
        f.inv().setLocked(true);
        check(h, SharingManager.invite(f.storage(), OPEN, f.inv(), owner, eva, "Eva", InvestigationRole.READER, null).result()
                == SharingResult.NO_PERMISSION, "investigação bloqueada não aceita convites");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void revokeAndRemove(GameTestHelper h) {
        Fixture f = fixture();
        Actor owner = actor(f.owner(), "Dono");
        UUID adm = UUID.randomUUID(), ed = UUID.randomUUID(), adm2 = UUID.randomUUID(), le = UUID.randomUUID();
        for (Object[] p : new Object[][]{{adm, "Adm", InvestigationRole.ADMIN}, {ed, "Ed", InvestigationRole.EDITOR},
                {adm2, "Adm2", InvestigationRole.ADMIN}, {le, "Le", InvestigationRole.READER}}) {
            Invitation i = invite(h, f, owner, (UUID) p[0], (String) p[1], (InvestigationRole) p[2], null);
            SharingManager.accept(f.storage(), OPEN, i.id(), (UUID) p[0], (String) p[1]);
        }
        check(h, f.inv().members().size() == 4, "quatro participantes");

        // Revogar uma permissão específica sem remover.
        check(h, SharingManager.setPermission(f.storage(), f.inv(), owner, ed, CREATE_NOTES, false) == SharingResult.OK, "revogar");
        check(h, f.inv().hasAccess(ed) && !PermissionManager.has(f.inv(), ed, false, false, CREATE_NOTES),
                "editor continua participando, sem criar notas");
        check(h, SharingManager.setPermission(f.storage(), f.inv(), owner, ed, VIEW, false) == SharingResult.PERMISSION_NOT_ALLOWED,
                "VIEW não é retirada isoladamente");
        check(h, SharingManager.setPermission(f.storage(), f.inv(), actor(adm, "Adm"), le, ADD_ELEMENTS, true)
                == SharingResult.NO_PERMISSION, "administrador não altera permissões");

        // Papel novo descarta ajustes individuais.
        check(h, SharingManager.setRole(f.storage(), f.inv(), owner, ed, InvestigationRole.READER) == SharingResult.OK, "trocar papel");
        check(h, f.inv().members().get(ed).effectivePermissions().equals(EnumSet.of(VIEW)), "leitor só visualiza");

        // Administrador com MANAGE_MEMBERS remove leitores, mas não outro administrador nem o dono.
        Actor admActor = actor(adm, "Adm");
        check(h, SharingManager.removeMember(f.storage(), f.inv(), admActor, le) == SharingResult.NO_PERMISSION,
                "sem MANAGE_MEMBERS não remove");
        SharingManager.setPermission(f.storage(), f.inv(), owner, adm, MANAGE_MEMBERS, true);
        check(h, SharingManager.removeMember(f.storage(), f.inv(), admActor, adm2) == SharingResult.NO_PERMISSION,
                "não remove outro administrador");
        check(h, SharingManager.removeMember(f.storage(), f.inv(), admActor, f.owner()) == SharingResult.IS_OWNER, "não remove o dono");
        check(h, SharingManager.removeMember(f.storage(), f.inv(), admActor, le) == SharingResult.OK, "remove leitor");
        check(h, !f.inv().hasAccess(le) && !PermissionManager.has(f.inv(), le, false, false, VIEW), "removido perde o acesso");
        check(h, f.storage().sharedWith(le).isEmpty(), "removido não vê mais a investigação");

        // Sair por conta própria e revogação total pelo dono.
        check(h, SharingManager.removeMember(f.storage(), f.inv(), actor(ed, "Ed"), ed) == SharingResult.OK, "participante sai");
        check(h, SharingManager.removeMember(f.storage(), f.inv(), owner, adm2) == SharingResult.OK, "dono revoga administrador");
        check(h, f.inv().members().keySet().equals(java.util.Set.of(adm)), "só o administrador resta");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void transferOwnership(GameTestHelper h) {
        Fixture f = fixture();
        Actor owner = actor(f.owner(), "Dono");
        UUID bia = UUID.randomUUID(), caio = UUID.randomUUID();
        Invitation i = invite(h, f, owner, bia, "Bia", InvestigationRole.EDITOR, null);
        SharingManager.accept(f.storage(), OPEN, i.id(), bia, "Bia");

        check(h, SharingManager.transferOwnership(f.storage(), 4, f.inv(), owner, bia, "caso lima")
                == SharingResult.CONFIRMATION_MISMATCH, "confirmação precisa do nome exato");
        check(h, SharingManager.transferOwnership(f.storage(), 4, f.inv(), owner, caio, "Caso Lima")
                == SharingResult.NOT_MEMBER, "só para quem já participa");
        check(h, SharingManager.transferOwnership(f.storage(), 4, f.inv(), actor(bia, "Bia"), bia, "Caso Lima")
                == SharingResult.NO_PERMISSION, "participante não transfere");
        for (int n = 0; n < 4; n++) InvestigationManager.create(f.storage(), 4, bia, "Bia", "Própria " + n, "");
        check(h, SharingManager.transferOwnership(f.storage(), 4, f.inv(), owner, bia, "Caso Lima")
                == SharingResult.TARGET_LIMIT_REACHED, "respeita o limite do novo dono");
        f.storage().player(bia).setLimitOverride(5);
        check(h, SharingManager.transferOwnership(f.storage(), 4, f.inv(), owner, bia, " Caso Lima ") == SharingResult.OK,
                "transferência confirmada");
        check(h, f.inv().isOwner(bia) && f.inv().ownerName().equals("Bia"), "Bia é a nova dona");
        check(h, !f.inv().members().containsKey(bia), "nova dona não fica duplicada como participante");
        InvestigationMember old = f.inv().members().get(f.owner());
        check(h, old != null && old.role() == InvestigationRole.ADMIN, "antigo dono vira administrador");
        check(h, !PermissionManager.has(f.inv(), f.owner(), false, false, TRANSFER_OWNERSHIP), "antigo dono perde o controle total");
        check(h, f.storage().ownedBy(bia).contains(f.inv()) && f.storage().sharedWith(f.owner()).contains(f.inv()),
                "listas próprias e compartilhadas atualizadas");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void invitationPersistence(GameTestHelper h) {
        Fixture f = fixture();
        UUID bia = UUID.randomUUID();
        Invitation i = invite(h, f, actor(f.owner(), "Dono"), bia, "Bia", InvestigationRole.EDITOR,
                EnumSet.of(VIEW, ADD_ELEMENTS, INVITE));
        long rev = f.inv().revision();
        CompoundTag tag = f.storage().save(new CompoundTag());
        InvestigationStorage loaded = InvestigationStorage.load(tag);
        Invitation back = loaded.invitation(i.id());
        check(h, back != null, "convite pendente deveria persistir");
        check(h, back.invitee().equals(bia) && back.role() == InvestigationRole.EDITOR
                && back.permissions().equals(EnumSet.of(VIEW, ADD_ELEMENTS, INVITE)), "dados do convite preservados");
        check(h, loaded.get(f.inv().id()).revision() == rev, "revisão preservada");
        check(h, SharingManager.accept(loaded, OPEN, i.id(), bia, "Bia") == SharingResult.OK, "aceitar após recarregar");
        InvestigationStorage again = InvestigationStorage.load(loaded.save(new CompoundTag()));
        check(h, again.get(f.inv().id()).members().get(bia).effectivePermissions().equals(EnumSet.of(VIEW, ADD_ELEMENTS, INVITE)),
                "permissões individuais persistem após aceitar");
        check(h, again.invitationsFor(bia).isEmpty(), "convite aceito não volta ao recarregar");

        // Investigação removida leva junto seus convites.
        UUID caio = UUID.randomUUID();
        invite(h, new Fixture(again, again.get(f.inv().id()), f.owner()), actor(f.owner(), "Dono"), caio, "Caio",
                InvestigationRole.READER, null);
        again.remove(f.inv().id());
        check(h, again.invitationsFor(caio).isEmpty(), "convites órfãos removidos");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public static void playerNameRefresh(GameTestHelper h) {
        Fixture f = fixture();
        UUID bia = UUID.randomUUID();
        Invitation i = invite(h, f, actor(f.owner(), "Dono"), bia, "Bia", InvestigationRole.READER, null);
        SharingManager.accept(f.storage(), OPEN, i.id(), bia, "Bia");
        SharingManager.refreshPlayerName(f.storage(), bia, "BiaNova");
        SharingManager.refreshPlayerName(f.storage(), f.owner(), "DonoNovo");
        check(h, f.inv().members().get(bia).playerName().equals("BiaNova"), "nome do participante atualizado");
        check(h, f.inv().ownerName().equals("DonoNovo"), "nome do dono atualizado");
        h.succeed();
    }
}
