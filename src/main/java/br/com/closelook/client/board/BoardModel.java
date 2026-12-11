package br.com.closelook.client.board;

import br.com.closelook.board.BoardDelta;
import br.com.closelook.board.BoardRules;
import br.com.closelook.investigation.InvestigationElement;
import br.com.closelook.investigation.InvestigationGroup;
import br.com.closelook.investigation.InvestigationRelation;
import br.com.closelook.network.dto.BoardView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Cópia local do quadro no cliente; recebe o estado completo e depois os deltas do servidor. */
public final class BoardModel {
    public final Map<UUID, InvestigationElement> elements = new LinkedHashMap<>();
    public final Map<UUID, InvestigationRelation> relations = new LinkedHashMap<>();
    public final Map<UUID, InvestigationGroup> groups = new LinkedHashMap<>();

    public void replace(BoardView view) {
        elements.clear();
        relations.clear();
        groups.clear();
        view.elements().forEach(e -> elements.put(e.id(), e));
        view.relations().forEach(r -> relations.put(r.id(), r));
        view.groups().forEach(g -> groups.put(g.id(), g));
    }

    public void apply(BoardDelta d) {
        d.removedElements.forEach(elements::remove);
        d.elements.forEach(e -> elements.put(e.id(), e));
        d.removedRelations.forEach(relations::remove);
        d.relations.forEach(r -> relations.put(r.id(), r));
        d.removedGroups.forEach(groups::remove);
        d.groups.forEach(g -> groups.put(g.id(), g));
    }

    public List<InvestigationElement> membersOf(UUID group) {
        List<InvestigationElement> out = new ArrayList<>();
        for (InvestigationElement e : elements.values()) if (group.equals(e.groupId())) out.add(e);
        return out;
    }

    /** Notas que apontam para o elemento. */
    public List<InvestigationElement> notesLinkedTo(UUID element) {
        List<InvestigationElement> out = new ArrayList<>();
        for (InvestigationElement e : elements.values()) if (element.equals(BoardRules.linked(e))) out.add(e);
        return out;
    }
}
