package br.com.closelook.network.dto;

import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.network.AccessContext;
import br.com.closelook.sharing.InvestigationPermission;
import net.minecraft.network.FriendlyByteBuf;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Quadro completo enviado ao abrir (ou ressincronizar) para quem pode visualizar a investigação. */
public record BoardView(UUID investigationId, String name, EnumSet<InvestigationPermission> permissions, int maxElements,
                        List<InvestigationElement> elements, List<InvestigationRelation> relations,
                        List<InvestigationGroup> groups, AccessContext context) {

    public boolean can(InvestigationPermission p) {
        return permissions.contains(p);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(investigationId);
        buf.writeUtf(name);
        buf.writeEnumSet(permissions, InvestigationPermission.class);
        buf.writeVarInt(maxElements);
        buf.writeCollection(elements, (b, e) -> e.write(b));
        buf.writeCollection(relations, (b, r) -> r.write(b));
        buf.writeCollection(groups, (b, g) -> g.write(b));
        context.write(buf);
    }

    public static BoardView read(FriendlyByteBuf buf) {
        return new BoardView(buf.readUUID(), buf.readUtf(), buf.readEnumSet(InvestigationPermission.class), buf.readVarInt(),
                buf.readList(InvestigationElement::read), buf.readList(InvestigationRelation::read),
                buf.readList(InvestigationGroup::read), AccessContext.read(buf));
    }
}
