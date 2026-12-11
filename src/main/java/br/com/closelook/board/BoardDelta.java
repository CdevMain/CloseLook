package br.com.closelook.board;

import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.investigation.InvestigationRelation;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Conjunto de mudanças do quadro produzido por uma operação. Enviado apenas com o que mudou,
 * para não retransmitir o quadro inteiro a cada movimento.
 */
public final class BoardDelta {
    public final List<InvestigationElement> elements = new ArrayList<>();
    public final List<UUID> removedElements = new ArrayList<>();
    public final List<InvestigationRelation> relations = new ArrayList<>();
    public final List<UUID> removedRelations = new ArrayList<>();
    public final List<InvestigationGroup> groups = new ArrayList<>();
    public final List<UUID> removedGroups = new ArrayList<>();

    public boolean isEmpty() {
        return elements.isEmpty() && removedElements.isEmpty() && relations.isEmpty() && removedRelations.isEmpty()
                && groups.isEmpty() && removedGroups.isEmpty();
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeCollection(elements, (b, e) -> e.write(b));
        buf.writeCollection(removedElements, FriendlyByteBuf::writeUUID);
        buf.writeCollection(relations, (b, r) -> r.write(b));
        buf.writeCollection(removedRelations, FriendlyByteBuf::writeUUID);
        buf.writeCollection(groups, (b, g) -> g.write(b));
        buf.writeCollection(removedGroups, FriendlyByteBuf::writeUUID);
    }

    public static BoardDelta read(FriendlyByteBuf buf) {
        BoardDelta d = new BoardDelta();
        d.elements.addAll(buf.readList(InvestigationElement::read));
        d.removedElements.addAll(buf.readList(FriendlyByteBuf::readUUID));
        d.relations.addAll(buf.readList(InvestigationRelation::read));
        d.removedRelations.addAll(buf.readList(FriendlyByteBuf::readUUID));
        d.groups.addAll(buf.readList(InvestigationGroup::read));
        d.removedGroups.addAll(buf.readList(FriendlyByteBuf::readUUID));
        return d;
    }
}
