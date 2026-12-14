package br.com.closelook.book;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lê o HTML de leitura on-line do Project Gutenberg e devolve o livro já separado nas páginas da edição impressa (os
 * números que ficam ao lado do texto). Mantém títulos, itálico, negrito, alinhamento, recuos, versos, fios e as imagens
 * no lugar em que aparecem; o cabeçalho e a licença do site ficam de fora. Livros sem números de página são divididos
 * por capítulo e pelo tamanho da folha.
 */
public final class GutenbergParser {
    /** Livro lido. Nas imagens, {@code BookBlock.image} ainda é o endereço relativo (images/x.jpg). */
    public static final class Parsed {
        public String title = "", author = "", language = "", cover = "";
        public final List<BookPage> pages = new ArrayList<>();
        /** A edição tem números de página (senão, a numeração é a das folhas). */
        public boolean numbered;

        /** Imagens diferentes nas primeiras {@code count} folhas, na ordem em que aparecem. */
        public Set<String> images(int count) {
            Set<String> all = new java.util.LinkedHashSet<>();
            for (BookPage p : pages.subList(0, Math.min(count, pages.size())))
                for (BookBlock b : p.blocks) if (b.kind == BookBlock.Kind.IMAGE) all.add(b.image);
            return all;
        }

        /** Quantas folhas importar para ir até a página impressa {@code label} (inclusive); 0 se ela não existe. */
        public int countUpTo(String label) {
            String want = label.trim();
            for (int i = pages.size() - 1; i >= 0; i--) if (pages.get(i).label.equalsIgnoreCase(want)) return i + 1;
            return 0;
        }

        public String lastLabel() {
            for (int i = pages.size() - 1; i >= 0; i--) if (!pages.get(i).label.isEmpty()) return pages.get(i).label;
            return "";
        }
    }

    /** Estilo herdado pelos elementos. */
    private static final class Style implements Cloneable {
        String tag = "", classes = "";
        boolean bold, italic, underline, upper, pre, heading, table, floating, dropCap;
        int align = BookBlock.LEFT;
        float indent, left, size = 1f, width = -1;
        int list; // 0 nada, -1 marcadores, 1.. numerada (próximo número)

        Style child(String tag, String classes) {
            try {
                Style s = (Style) clone();
                s.tag = tag;
                s.classes = classes;
                return s;
            } catch (CloneNotSupportedException e) {
                throw new AssertionError(e);
            }
        }
    }

    private static final Set<String> VOID = Set.of("br", "hr", "img", "meta", "link", "input", "col", "area", "base", "wbr", "source", "embed");
    private static final Set<String> BLOCKS = Set.of("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "ul", "ol", "li", "dl", "dt",
            "dd", "table", "tr", "caption", "figure", "figcaption", "section", "article", "header", "footer", "pre", "center", "address", "aside",
            "nav", "main", "body");
    private static final Set<String> SKIP = Set.of("script", "style", "head", "title", "noscript", "svg", "math", "object", "audio", "video");
    private static final Set<String> NUMBER_CLASSES = Set.of("pagenum", "pageno", "pagenumber", "page-number", "pgnum", "pagebreak", "pb");
    private static final Pattern ATTR = Pattern.compile("([a-zA-Z_:][-\\w:.]*)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+)))?");
    private static final Pattern SELECTOR = Pattern.compile("([a-z][a-z0-9]*)?(?:\\.([\\w-]+))?");
    private static final Pattern LENGTH = Pattern.compile("(-?[0-9]*\\.?[0-9]+)\\s*(em|rem|ex|%|px|pt)?");
    private static final Pattern ROMAN = Pattern.compile("(?i)[ivxlcdm]+"), NUMBER = Pattern.compile("[0-9]+[a-z]?");
    /** Largura da coluna de texto do site, em "em": as figuras com largura em em são proporcionais a ela. */
    private static final float COLUMN_EM = 45f;

    private final String html;
    private final Map<String, Map<String, String>> css = new HashMap<>();
    private final Parsed out = new Parsed();
    private final ArrayDeque<Style> stack = new ArrayDeque<>();

    private final StringBuilder text = new StringBuilder();
    private final List<int[]> spans = new ArrayList<>();
    private Style blockStyle;
    private boolean continued, skippedCapital;
    private StringBuilder pageNumber;
    private int pageNumberDepth;
    private String pageNumberHint = "";
    private int skipDepth;
    private int cells;
    private int tailFrom = -1;
    private int chapterCut = -1;
    private BookPage page = new BookPage();

    private GutenbergParser(String html) {
        this.html = html;
    }

    public static Parsed parse(String html) {
        GutenbergParser p = new GutenbergParser(html);
        p.metadata();
        p.styles();
        p.body();
        p.finish();
        return p.out;
    }

    // ------------------------------------------------------------------ dados do livro

    private void metadata() {
        out.title = field("Title");
        out.author = field("Author");
        out.language = field("Language");
        if (out.title.isEmpty()) {
            Matcher m = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(html);
            if (m.find()) out.title = plain(m.group(1)).replaceAll("(?i)\\s*\\|\\s*Project Gutenberg.*$", "")
                    .replaceAll("(?i)^The Project Gutenberg eBook of\\s+", "");
        }
        if (out.author.isEmpty()) {
            Matcher m = Pattern.compile("<meta[^>]*name=\"(?:dc\\.creator|author|marcrel\\.aut)\"[^>]*content=\"([^\"]*)\"",
                    Pattern.CASE_INSENSITIVE).matcher(html);
            if (m.find()) out.author = plain(m.group(1));
        }
    }

    /** Campo do cabeçalho do site ({@code <strong>Title</strong>: ...}). */
    private String field(String name) {
        Matcher m = Pattern.compile("<strong>\\s*" + name + "\\s*</strong>\\s*:?(.*?)</(?:p|div|dd|li)>", Pattern.DOTALL).matcher(html);
        return m.find() ? plain(m.group(1)) : "";
    }

    private static String plain(String s) {
        return entities(s.replaceAll("<[^>]*>", " ")).replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ CSS (só o que muda a página)

    private void styles() {
        Matcher m = Pattern.compile("<style[^>]*>(.*?)</style>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(html);
        while (m.find()) rules(m.group(1).replaceAll("(?s)/\\*.*?\\*/", "").replace("<!--", "").replace("-->", ""));
    }

    private void rules(String s) {
        int i = 0;
        while (i < s.length()) {
            int open = s.indexOf('{', i);
            if (open < 0) return;
            String sel = s.substring(i, open).trim();
            int depth = 1, j = open + 1;
            while (j < s.length() && depth > 0) {
                char c = s.charAt(j++);
                if (c == '{') depth++;
                else if (c == '}') depth--;
            }
            if (!sel.startsWith("@")) {
                Map<String, String> decl = declarations(s.substring(open + 1, Math.max(open + 1, j - 1)));
                for (String one : sel.split(",")) {
                    one = one.trim();
                    if (one.isEmpty() || one.contains("x-ebookmaker") || one.contains("#") || one.contains(":") || one.contains("[")) continue;
                    String[] parts = one.split("[\\s>+~]+");
                    String last = parts[parts.length - 1];
                    Matcher m = SELECTOR.matcher(last);
                    if (!m.matches() || parts.length > 1 && m.group(2) == null) continue;
                    css.computeIfAbsent(last, k -> new HashMap<>()).putAll(decl);
                }
            }
            i = j;
        }
    }

    private static Map<String, String> declarations(String body) {
        Map<String, String> d = new LinkedHashMap<>();
        for (String p : body.split(";")) {
            int c = p.indexOf(':');
            if (c > 0) d.put(p.substring(0, c).trim().toLowerCase(Locale.ROOT),
                    p.substring(c + 1).replace("!important", "").trim().toLowerCase(Locale.ROOT));
        }
        return d;
    }

    private Map<String, String> styleOf(String tag, String classes, String inline) {
        Map<String, String> d = new HashMap<>();
        if (!tag.equals("body") && !tag.equals("html") && css.containsKey(tag)) d.putAll(css.get(tag));
        for (String prefix : new String[]{"", tag})
            for (String c : classes.split("\\s+")) {
                Map<String, String> r = css.get(prefix + "." + c);
                if (!c.isEmpty() && r != null) d.putAll(r);
            }
        if (inline != null) d.putAll(declarations(inline));
        return d;
    }

    /** Medida em "em"; NaN se não for número. Porcentagem é da coluna. */
    private static float em(String v) {
        if (v == null) return Float.NaN;
        Matcher m = LENGTH.matcher(v.trim());
        if (!m.matches()) return Float.NaN;
        float n = Float.parseFloat(m.group(1));
        String u = m.group(2);
        if (u == null) return n == 0 ? 0 : Float.NaN;
        return switch (u) {
            case "%" -> n / 100f * COLUMN_EM;
            case "px" -> n / 16f;
            case "pt" -> n / 12f;
            case "ex" -> n / 2f;
            default -> n;
        };
    }

    private void apply(Style s, Map<String, String> d) {
        switch (d.getOrDefault("text-align", "")) {
            case "center" -> s.align = BookBlock.CENTER;
            case "right" -> s.align = BookBlock.RIGHT;
            case "left" -> s.align = BookBlock.LEFT;
            case "justify" -> s.align = BookBlock.JUSTIFY;
            default -> {
            }
        }
        float ti = em(d.get("text-indent"));
        if (!Float.isNaN(ti)) s.indent = ti;
        for (String k : new String[]{"margin-left", "padding-left"}) {
            float l = em(d.get(k));
            if (!Float.isNaN(l) && l > 0 && l < 20) s.left += l;
        }
        String fs = d.getOrDefault("font-style", ""), fw = d.getOrDefault("font-weight", ""), fv = d.getOrDefault("font-variant", "");
        if (fs.equals("italic") || fs.equals("oblique")) s.italic = true;
        if (fs.equals("normal")) s.italic = false;
        if (fw.equals("bold") || fw.equals("bolder") || fw.matches("[6-9]00")) s.bold = true;
        if (fw.equals("normal")) s.bold = false;
        if (fv.contains("small-caps") || d.getOrDefault("text-transform", "").equals("uppercase")) s.upper = true;
        if (fv.equals("normal")) s.upper = false;
        if (d.getOrDefault("text-decoration", "").contains("underline")) s.underline = true;
        String size = d.getOrDefault("font-size", "");
        if (size.endsWith("%") || size.endsWith("em")) {
            float n = em(size);
            if (!Float.isNaN(n)) s.size = clampSize(s.size * (size.endsWith("%") ? n / COLUMN_EM : n));
        } else if (size.equals("small") || size.equals("smaller")) s.size = clampSize(s.size * 0.88f);
        else if (size.equals("large") || size.equals("larger")) s.size = clampSize(s.size * 1.15f);
        String fl = d.getOrDefault("float", "");
        if (fl.equals("left") || fl.equals("right")) s.floating = true;
        float w = em(d.get("width"));
        if (!Float.isNaN(w) && w > 0) s.width = w / COLUMN_EM;
    }

    private static float clampSize(float f) {
        return Math.max(0.8f, Math.min(1.8f, f));
    }

    // ------------------------------------------------------------------ corpo

    private void body() {
        String lower = html.toLowerCase(Locale.ROOT);
        int i = Math.max(0, lower.indexOf("<body"));
        stack.push(new Style());
        int n = html.length();
        while (i < n) {
            int lt = html.indexOf('<', i);
            if (lt < 0) lt = n;
            if (lt > i) characters(entities(html.substring(i, lt)));
            if (lt >= n) break;
            if (html.startsWith("<!--", lt)) {
                int e = html.indexOf("-->", lt);
                i = e < 0 ? n : e + 3;
                continue;
            }
            int gt = tagEnd(lt + 1);
            if (gt < 0) break;
            String raw = html.substring(lt + 1, gt);
            i = gt + 1;
            if (raw.startsWith("!") || raw.startsWith("?")) continue;
            if (raw.startsWith("/")) {
                close(raw.substring(1).trim().toLowerCase(Locale.ROOT));
                continue;
            }
            int e = 0;
            while (e < raw.length() && (Character.isLetterOrDigit(raw.charAt(e)) || raw.charAt(e) == ':')) e++;
            if (e == 0) {
                characters("<" + entities(raw) + ">");
                continue;
            }
            String tag = raw.substring(0, e).toLowerCase(Locale.ROOT);
            if (SKIP.contains(tag)) {
                int end = lower.indexOf("</" + tag, i);
                if (end >= 0) {
                    int g = html.indexOf('>', end);
                    i = g < 0 ? n : g + 1;
                }
                continue;
            }
            open(tag, attributes(raw.substring(e)), raw.endsWith("/"));
        }
    }

    /** Fim da etiqueta, ignorando o sinal de maior dentro de aspas. */
    private int tagEnd(int from) {
        char quote = 0;
        for (int i = from; i < html.length(); i++) {
            char c = html.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '>') return i;
            else if ((c == '"' || c == '\'') && html.charAt(from) != '/') quote = c;
        }
        return -1;
    }

    private static Map<String, String> attributes(String s) {
        Map<String, String> a = new HashMap<>();
        Matcher m = ATTR.matcher(s);
        while (m.find()) {
            String v = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4) != null ? m.group(4) : "";
            a.putIfAbsent(m.group(1).toLowerCase(Locale.ROOT), entities(v));
        }
        return a;
    }

    private static boolean isPageNumber(String tag, String classes, Map<String, String> a) {
        if (!tag.equals("span") && !tag.equals("a") && !tag.equals("div") && !tag.equals("p")) return false;
        if ("doc-pagebreak".equals(a.get("role"))) return true;
        for (String c : classes.toLowerCase(Locale.ROOT).split("\\s+")) if (NUMBER_CLASSES.contains(c)) return true;
        return false;
    }

    private void open(String tag, Map<String, String> a, boolean selfClosed) {
        String classes = a.getOrDefault("class", ""), id = a.getOrDefault("id", "");
        Style parent = stack.peek();
        boolean empty = VOID.contains(tag) || selfClosed;
        if (skipDepth > 0 || pageNumber != null) {
            if (!empty) {
                stack.push(parent.child(tag, classes));
                if (skipDepth > 0) skipDepth++;
                else pageNumberDepth++;
            }
            return;
        }
        // Cabeçalho, licença e rodapé do site.
        if (id.equals("pg-header") || id.equals("pg-footer") || classes.contains("pg-boilerplate") || id.equals("pg-start-separator")
                || id.equals("pg-end-separator")) {
            endBlock();
            skip(parent, tag, classes, empty);
            return;
        }
        if (isPageNumber(tag, classes, a)) {
            pageNumberHint = a.getOrDefault("title", "");
            if (pageNumberHint.isEmpty()) pageNumberHint = id;
            if (empty) {
                startPage(label("", pageNumberHint));
                return;
            }
            stack.push(parent.child(tag, classes));
            pageNumber = new StringBuilder();
            pageNumberDepth = 1;
            return;
        }
        Map<String, String> d = styleOf(tag, classes, a.get("style"));
        if ("none".equals(d.get("display"))) {
            skip(parent, tag, classes, empty);
            return;
        }
        if (tag.equals("br")) {
            if (parent.table) space();
            else lineBreak();
            return;
        }
        if (tag.equals("hr")) {
            rule(parent, classes, a, d);
            return;
        }
        if (tag.equals("img")) {
            image(a, classes, d);
            return;
        }
        if (VOID.contains(tag)) return;
        Style s = parent.child(tag, classes);
        boolean block = BLOCKS.contains(tag);
        if (block) {
            if (!parent.table || tag.equals("tr") || tag.equals("table") || tag.equals("caption")) endBlock();
            else space();
            boolean box = tag.equals("div") || tag.equals("figure");
            s.width = box ? parent.width : -1;
            s.floating = parent.floating && (box || tag.equals("figcaption"));
            if (!box && !tag.equals("section")) s.indent = 0;
            s.dropCap = classes.contains("drop-cap") || classes.contains("dropcap");
        }
        defaults(tag, parent, s);
        if (tag.equals("td") || tag.equals("th")) {
            if (cells++ > 0 && text.length() > 0) {
                trimEnd();
                tailFrom = text.length();
                text.append("   ");
            }
        } else if (!s.table || !block) apply(s, d);
        if (tag.equals("div") && (classes.contains("chapter") || "always".equals(d.get("page-break-before")))) chapterBreak();
        if (selfClosed) return;
        stack.push(s);
        if (tag.equals("li")) {
            if (parent.list != 0) characters(parent.list > 0 ? parent.list + ". " : "• ");
            if (parent.list > 0) parent.list++;
        }
    }

    private void skip(Style parent, String tag, String classes, boolean empty) {
        if (empty) return;
        stack.push(parent.child(tag, classes));
        skipDepth = 1;
    }

    /** Aparência que o navegador dá a cada elemento. */
    private void defaults(String tag, Style parent, Style s) {
        switch (tag) {
            case "p" -> {
                if (!s.table) s.align = parent.align == BookBlock.CENTER || parent.align == BookBlock.RIGHT ? parent.align : BookBlock.JUSTIFY;
            }
            case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                s.align = BookBlock.CENTER;
                s.heading = true;
                s.bold = true;
                s.size = new float[]{1.6f, 1.4f, 1.2f, 1.1f, 1f, 1f}[tag.charAt(1) - '1'];
            }
            case "i", "em", "cite", "dfn", "var" -> s.italic = !parent.italic;
            case "b", "strong", "th" -> s.bold = true;
            case "u", "ins" -> s.underline = true;
            case "center", "caption", "figcaption" -> s.align = BookBlock.CENTER;
            case "blockquote", "dd" -> s.left += 2;
            case "pre" -> {
                s.pre = true;
                s.align = BookBlock.LEFT;
            }
            case "ul", "ol" -> {
                s.list = tag.equals("ul") ? -1 : 1;
                s.left += 1.5f;
            }
            case "table" -> {
                s.table = true;
                s.align = BookBlock.LEFT;
                s.left = 0;
                s.indent = 0;
            }
            case "tr" -> {
                cells = 0;
                tailFrom = -1;
            }
            default -> {
            }
        }
    }

    private void rule(Style parent, String classes, Map<String, String> a, Map<String, String> d) {
        endBlock();
        if (classes.contains("chap")) {
            chapterBreak();
            return;
        }
        if (classes.contains("transition") || "hidden".equals(d.get("visibility"))) return;
        Style s = parent.child("hr", classes);
        s.width = 0.33f;
        apply(s, d);
        float w = em(a.get("width"));
        if (!Float.isNaN(w) && w > 0) s.width = w / COLUMN_EM;
        BookBlock b = new BookBlock(BookBlock.Kind.RULE);
        b.width = Math.max(0.05f, Math.min(1f, s.width));
        page.blocks.add(b);
    }

    private void close(String tag) {
        if (VOID.contains(tag)) return;
        boolean known = false;
        for (Style s : stack) if (s.tag.equals(tag)) known = true;
        if (!known) return;
        // Etiquetas esquecidas abertas (</p>, </li>) fecham junto.
        while (stack.size() > 1) {
            Style s = stack.pop();
            if (skipDepth > 0) skipDepth--;
            else if (pageNumber != null) {
                if (--pageNumberDepth == 0) {
                    String l = label(pageNumber.toString(), pageNumberHint);
                    pageNumber = null;
                    startPage(l);
                }
            } else if (BLOCKS.contains(s.tag)) {
                if (s.table && !s.tag.equals("tr") && !s.tag.equals("table") && !s.tag.equals("caption")) space();
                else endBlock();
            }
            if (s.tag.equals(tag)) return;
        }
    }

    /** "[Pg 12]", "{xiv}", "12" ou, sem texto, o id "Page_12". */
    static String label(String shown, String hint) {
        for (String raw : new String[]{shown, hint}) {
            String s = raw.replace('\u00a0', ' ').replaceAll("[\\[\\](){}|]", " ").replaceAll("(?i)\\b(page|pag|pg|p)\\b[._ ]*", " ")
                    .replaceAll("(?i)page[_-]?", " ").trim();
            if (s.isEmpty()) continue;
            String[] parts = s.split("[\\s_-]+");
            String last = parts[parts.length - 1];
            if (NUMBER.matcher(last).matches() || ROMAN.matcher(last).matches()) return last;
        }
        return "";
    }

    // ------------------------------------------------------------------ texto

    private void characters(String s) {
        if (skipDepth > 0 || s.isEmpty()) return;
        if (pageNumber != null) {
            pageNumber.append(s);
            return;
        }
        Style st = stack.peek();
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (st.pre && cp == '\n') {
                lineBreak();
                continue;
            }
            if (cp == 0xAD || cp == 0x200B || cp == 0xFEFF || cp == '\r') continue;
            if (cp == 0xA0 || cp == 0x2002 || cp == 0x2003 || cp == 0x2009) {
                put(" ", st);
                continue;
            }
            if (Character.isWhitespace(cp)) {
                if (st.pre && text.length() > 0) put(" ", st);
                else space();
                continue;
            }
            // A capitular já está na imagem ao lado: a letra escondida do parágrafo não aparece duas vezes.
            if (text.length() == 0 && st.dropCap && !continued && !skippedCapital && afterDropCap() && Character.isLetter(cp)) {
                skippedCapital = true;
                continue;
            }
            String c = new String(Character.toChars(cp));
            put(st.upper ? c.toUpperCase(Locale.ROOT) : c, st);
        }
    }

    private boolean afterDropCap() {
        if (page.blocks.isEmpty()) return false;
        BookBlock b = page.blocks.get(page.blocks.size() - 1);
        return b.kind == BookBlock.Kind.IMAGE && b.floating;
    }

    private void put(String s, Style st) {
        if (blockStyle == null) blockStyle = st;
        int f = (st.bold ? BookBlock.BOLD : 0) | (st.italic ? BookBlock.ITALIC : 0) | (st.underline ? BookBlock.UNDERLINE : 0);
        int from = text.length();
        text.append(s);
        if (f == 0) return;
        if (!spans.isEmpty()) {
            int[] l = spans.get(spans.size() - 1);
            if (l[1] == from && l[2] == f) {
                l[1] = text.length();
                return;
            }
        }
        spans.add(new int[]{from, text.length(), f});
    }

    private void space() {
        int n = text.length();
        if (n == 0 || text.charAt(n - 1) == ' ' || text.charAt(n - 1) == '\n') return;
        text.append(' ');
        if (!spans.isEmpty()) {
            int[] l = spans.get(spans.size() - 1);
            if (l[1] == n) l[1] = n + 1;
        }
    }

    private void trimEnd() {
        int n = text.length();
        while (n > 0 && text.charAt(n - 1) == ' ') n--;
        text.setLength(n);
        for (int[] s : spans) s[1] = Math.min(s[1], n);
    }

    private void lineBreak() {
        if (skipDepth > 0 || pageNumber != null || text.length() == 0) return;
        trimEnd();
        text.append('\n');
    }

    /** Fecha o parágrafo em construção e põe na página. */
    private void endBlock() {
        if (text.toString().isBlank()) {
            text.setLength(0);
            spans.clear();
            blockStyle = null;
        } else flush(false);
        continued = false;
        skippedCapital = false;
    }

    private void flush(boolean goesOn) {
        int n = text.length();
        while (n > 0 && (text.charAt(n - 1) == ' ' || text.charAt(n - 1) == '\n')) n--;
        if (n > 0 && blockStyle != null) {
            Style s = blockStyle;
            BookBlock b = BookBlock.text(text.substring(0, n));
            List<Integer> sp = new ArrayList<>();
            for (int[] x : spans) {
                int e = Math.min(x[1], n);
                if (x[0] < e) {
                    sp.add(x[0]);
                    sp.add(e);
                    sp.add(x[2]);
                }
            }
            b.spans = sp.stream().mapToInt(Integer::intValue).toArray();
            b.align = s.align;
            b.indent = continued || s.heading || s.align == BookBlock.CENTER || skippedCapital ? 0 : Math.max(-4, Math.min(6, s.indent));
            b.left = Math.max(0, Math.min(12, s.left));
            b.size = s.size;
            b.heading = s.heading;
            b.open = goesOn;
            // Última célula curta (o número da página, num sumário) vai para a direita.
            if (s.table && cells > 1 && tailFrom > 0 && tailFrom < n) {
                String tail = b.text.substring(tailFrom).trim();
                if (!tail.isEmpty() && tail.length() <= 12 && !tail.contains("\n")) {
                    b = b.slice(0, tailFrom);
                    b.open = false;
                    b.tail = tail;
                }
            }
            // Vírgula solta que sobra do título, no HTML do site, não é um parágrafo.
            if (!b.text.matches("[,.;]")) page.blocks.add(b);
        }
        text.setLength(0);
        spans.clear();
        blockStyle = null;
        tailFrom = -1;
    }

    private void image(Map<String, String> a, String classes, Map<String, String> d) {
        String src = a.getOrDefault("src", "");
        if (src.isEmpty() || src.startsWith("data:")) return;
        boolean inline = !text.toString().isBlank();
        if (inline) {
            flush(true);
            continued = true;
        }
        Style parent = stack.peek();
        Style s = parent.child("img", classes);
        float holder = parent.width;
        s.width = -1;
        apply(s, d);
        BookBlock b = new BookBlock(BookBlock.Kind.IMAGE);
        b.image = src;
        b.alt = a.getOrDefault("alt", "");
        if (b.alt.equalsIgnoreCase("decorative")) b.alt = "";
        if (b.alt.length() > 200) b.alt = b.alt.substring(0, 200) + "…";
        float w = s.width;
        if (holder > 0) w = classes.contains("w100") || w < 0 || w >= 0.99f ? holder : Math.min(w, holder);
        if (w <= 0) {
            String attr = a.get("width");
            float e = em(attr != null && attr.matches("[0-9]+") ? attr + "px" : attr);
            w = Float.isNaN(e) || e <= 0 ? -1 : e / COLUMN_EM;
        }
        b.aspect = 0.75f;
        b.width = w <= 0 ? -1 : Math.max(0.06f, Math.min(1f, w));
        boolean drop = classes.contains("drop-cap") || classes.contains("dropcap");
        if (drop && b.width < 0) b.width = 0.11f;
        b.floating = !inline && (s.floating || parent.floating || drop) && b.width > 0 && b.width <= 0.5f;
        page.blocks.add(b);
    }

    // ------------------------------------------------------------------ páginas

    /** Capítulo novo. Sem números de página, começa outra folha; com eles, só marca onde a próxima página pode começar. */
    private void chapterBreak() {
        if (page.blocks.isEmpty()) return;
        if (out.numbered) {
            if (chapterCut < 0 || hasTextFrom(chapterCut)) chapterCut = page.blocks.size();
            return;
        }
        if (!page.hasText()) return;
        out.pages.add(page);
        page = new BookPage();
    }

    private boolean hasTextFrom(int i) {
        for (; i < page.blocks.size(); i++) if (page.blocks.get(i).kind == BookBlock.Kind.TEXT) return true;
        return false;
    }

    private void startPage(String label) {
        if (label.isEmpty()) return;
        boolean midText = !text.toString().isBlank();
        if (midText) {
            flush(true);
            continued = true;
        }
        BookPage next = new BookPage();
        next.label = label;
        if (!out.numbered && !page.hasText() && !page.blocks.isEmpty() && !out.pages.isEmpty()) {
            // Vinheta que abre o capítulo, antes da marca de página: faz parte desta página.
            next.blocks.addAll(page.blocks);
            page.blocks.clear();
        } else if (chapterCut >= 0 && chapterCut < page.blocks.size() && !hasTextFrom(chapterCut) && !midText) {
            List<BookBlock> move = page.blocks.subList(chapterCut, page.blocks.size());
            next.blocks.addAll(move);
            move.clear();
        }
        chapterCut = -1;
        out.numbered = true;
        if (!page.blocks.isEmpty()) out.pages.add(page);
        page = next;
    }

    private void finish() {
        while (stack.size() > 1) stack.pop();
        endBlock();
        if (!page.blocks.isEmpty()) out.pages.add(page);
        takeCover();
        out.pages.removeIf(p -> p.blocks.isEmpty());
        for (BookPage p : out.pages)
            for (BookBlock b : p.blocks) if (b.kind == BookBlock.Kind.IMAGE && b.width < 0) b.width = 0.7f;
        // Com números impressos, a divisão em folhas espera as imagens (o tamanho delas decide o que cabe).
        if (!out.numbered) {
            List<BookPage> split = sheets(out.pages, false);
            out.pages.clear();
            out.pages.addAll(split);
        }
    }

    /** A imagem chamada "cover", no começo, é a capa: sai das páginas. */
    private void takeCover() {
        for (int i = 0; i < Math.min(4, out.pages.size()); i++)
            for (BookBlock b : out.pages.get(i).blocks)
                if (b.kind == BookBlock.Kind.IMAGE && b.image.toLowerCase(Locale.ROOT).contains("cover")) {
                    out.cover = b.image;
                    out.pages.get(i).blocks.remove(b);
                    return;
                }
    }

    /** Folhas do livro: cada página impressa vira uma folha; a que não couber continua na seguinte. */
    public static List<BookPage> sheets(List<BookPage> pages, boolean numbered) {
        List<BookPage> out = new ArrayList<>();
        for (BookPage p : pages) {
            p.part = 0;
            out.addAll(BookLayout.split(p));
        }
        if (!numbered) for (int i = 0; i < out.size(); i++) {
            out.get(i).label = Integer.toString(i + 1);
            out.get(i).part = 0;
        }
        return out;
    }

    // ------------------------------------------------------------------ entidades

    private static final Map<String, String> NAMED = new HashMap<>();

    static {
        String latin = "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 acute micro para middot "
                + "cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave "
                + "Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig agrave aacute "
                + "acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute ocirc otilde ouml "
                + "divide oslash ugrave uacute ucirc uuml yacute thorn yuml";
        int c = 160;
        for (String n : latin.split(" ")) NAMED.put(n, String.valueOf((char) c++));
        String[][] more = {{"amp", "&"}, {"lt", "<"}, {"gt", ">"}, {"quot", "\""}, {"apos", "'"}, {"mdash", "—"}, {"ndash", "–"},
                {"lsquo", "‘"}, {"rsquo", "’"}, {"ldquo", "“"}, {"rdquo", "”"}, {"sbquo", "‚"}, {"bdquo", "„"}, {"hellip", "…"},
                {"dagger", "†"}, {"Dagger", "‡"}, {"bull", "•"}, {"emsp", "\u2003"}, {"ensp", "\u2002"}, {"thinsp", "\u2009"}, {"OElig", "Œ"},
                {"oelig", "œ"}, {"prime", "′"}, {"Prime", "″"}, {"zwnj", ""}, {"zwj", ""}, {"lsaquo", "‹"}, {"rsaquo", "›"}, {"euro", "€"},
                {"trade", "™"}, {"minus", "−"}};
        for (String[] m : more) NAMED.put(m[0], m[1]);
    }

    static String entities(String s) {
        int a = s.indexOf('&');
        if (a < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        int i = 0;
        while (a >= 0) {
            b.append(s, i, a);
            int e = s.indexOf(';', a);
            String r = null;
            if (e > a + 1 && e - a <= 10) {
                String n = s.substring(a + 1, e);
                if (n.startsWith("#")) {
                    try {
                        boolean hex = n.startsWith("#x") || n.startsWith("#X");
                        int cp = hex ? Integer.parseInt(n.substring(2), 16) : Integer.parseInt(n.substring(1));
                        if (Character.isValidCodePoint(cp) && cp >= 32) r = new String(Character.toChars(cp));
                    } catch (NumberFormatException ignored) {
                        // fica como está
                    }
                } else r = NAMED.get(n);
            }
            if (r == null) {
                b.append('&');
                i = a + 1;
            } else {
                b.append(r);
                i = e + 1;
            }
            a = s.indexOf('&', i);
        }
        return b.append(s, i, s.length()).toString();
    }
}
