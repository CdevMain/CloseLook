package br.com.closelook.admin;

import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentPage;

import java.util.ArrayList;
import java.util.List;

/**
 * Comparação entre duas versões de um documento, página a página: linhas de texto removidas ("-") e
 * acrescentadas ("+"), e mudança na quantidade de imagens, sprites e notas.
 */
public final class DocumentDiff {
    public static final int MAX_LINES = 400;

    private DocumentDiff() {
    }

    public record Change(int page, char sign, String text) {
    }

    public static List<Change> compare(List<DocumentPage> a, List<DocumentPage> b) {
        List<Change> out = new ArrayList<>();
        int n = Math.max(a.size(), b.size());
        for (int i = 0; i < n && out.size() < MAX_LINES; i++) {
            DocumentPage pa = i < a.size() ? a.get(i) : null, pb = i < b.size() ? b.get(i) : null;
            if (pa == null) {
                out.add(new Change(i, '+', "[page]"));
                for (String s : text(pb)) out.add(new Change(i, '+', s));
                continue;
            }
            if (pb == null) {
                out.add(new Change(i, '-', "[page]"));
                for (String s : text(pa)) out.add(new Change(i, '-', s));
                continue;
            }
            lines(out, i, text(pa), text(pb));
            count(out, i, "[image]", pa, pb, DocumentLayer.Kind.IMAGE);
            count(out, i, "[sprite]", pa, pb, DocumentLayer.Kind.SPRITE);
            count(out, i, "[stamp]", pa, pb, DocumentLayer.Kind.STAMP);
            if (pa.notes != pb.notes) out.add(new Change(i, pb.notes > pa.notes ? '+' : '-', "[notes] " + pa.notes + " → " + pb.notes));
        }
        return out.size() > MAX_LINES ? out.subList(0, MAX_LINES) : out;
    }

    private static void count(List<Change> out, int page, String label, DocumentPage a, DocumentPage b, DocumentLayer.Kind kind) {
        long ca = a.layers.stream().filter(l -> l.kind == kind).count(), cb = b.layers.stream().filter(l -> l.kind == kind).count();
        if (ca != cb) out.add(new Change(page, cb > ca ? '+' : '-', label + " " + ca + " → " + cb));
    }

    /** Linhas de texto da página, na ordem das camadas. */
    public static List<String> text(DocumentPage p) {
        List<String> out = new ArrayList<>();
        if (p == null) return out;
        for (DocumentLayer l : p.layers)
            if (l.kind == DocumentLayer.Kind.TEXT)
                for (String s : l.text.split("\n", -1)) if (!s.isBlank()) out.add(s.strip());
        return out;
    }

    /** Diferença por maior subsequência comum. */
    static void lines(List<Change> out, int page, List<String> a, List<String> b) {
        int n = a.size(), m = b.size();
        int[][] lcs = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                lcs[i][j] = a.get(i).equals(b.get(j)) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
        int i = 0, j = 0;
        while (i < n && j < m) {
            if (a.get(i).equals(b.get(j))) {
                i++;
                j++;
            } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                out.add(new Change(page, '-', a.get(i++)));
            } else {
                out.add(new Change(page, '+', b.get(j++)));
            }
        }
        while (i < n) out.add(new Change(page, '-', a.get(i++)));
        while (j < m) out.add(new Change(page, '+', b.get(j++)));
    }
}
