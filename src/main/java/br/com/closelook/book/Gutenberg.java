package br.com.closelook.book;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Baixa o livro do Project Gutenberg. Do link colado pelo jogador só se aproveita o número do livro: o servidor monta o
 * endereço oficial ele mesmo, só fala com www.gutenberg.org por https e não segue redirecionamentos para outro lugar.
 */
public final class Gutenberg {
    public static final int MAX_HTML = 24 * 1024 * 1024, MAX_IMAGE = 16 * 1024 * 1024;
    private static final String HOST = "www.gutenberg.org";
    private static final Pattern LINK = Pattern.compile("(?i)^(?:https?://)?(?:www\\.)?gutenberg\\.org/(?:cache/epub/(\\d{1,7})/|ebooks/(\\d{1,7})|files/(\\d{1,7})/).*$");
    private static final Pattern IMAGE = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_./-]{0,200}\\.(?:jpe?g|png|gif)", Pattern.CASE_INSENSITIVE);

    private Gutenberg() {
    }

    /** Número do livro no link, ou 0 se não for um link do Project Gutenberg. */
    public static int bookId(String link) {
        if (link == null) return 0;
        Matcher m = LINK.matcher(link.trim());
        // "ebooks/80012" vem sem barra no fim: a expressão aceita os dois jeitos.
        if (!m.matches()) return 0;
        for (int g = 1; g <= 3; g++) if (m.group(g) != null) return Integer.parseInt(m.group(g));
        return 0;
    }

    public static String base(int id) {
        return "https://" + HOST + "/cache/epub/" + id + "/";
    }

    public static String pageUrl(int id) {
        return base(id) + "pg" + id + "-images.html";
    }

    /** Endereço de uma imagem do livro; nulo se apontar para fora da pasta dele. */
    public static String imageUrl(int id, String src) {
        if (!IMAGE.matcher(src).matches() || src.contains("..") || src.contains("//")) return null;
        return base(id) + src;
    }

    public interface Source {
        byte[] get(String url, int max) throws IOException;
    }

    /** Acesso de verdade à internet (os testes usam outro). */
    public static final Source WEB = new Source() {
        private HttpClient client;

        @Override
        public synchronized byte[] get(String url, int max) throws IOException {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || !HOST.equals(uri.getHost())) throw new IOException("endereço não permitido");
            if (client == null) client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(20)).build();
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(90)).header("User-Agent", "Mozilla/5.0 (compatible; ebook-reader)").build();
            try {
                HttpResponse<InputStream> r = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = r.body()) {
                    if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
                    byte[] data = in.readNBytes(max + 1);
                    if (data.length > max) throw new IOException("arquivo grande demais");
                    return data;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrompido", e);
            }
        }
    };

    public static String html(Source source, int id) throws IOException {
        return new String(source.get(pageUrl(id), MAX_HTML), StandardCharsets.UTF_8);
    }

    /** Imagem pronta para o jogo. {@code color} é a cor média das bordas (a lombada do livro usa a da capa). */
    public record Picture(String hash, byte[] png, int width, int height, int color) {
    }

    /** Converte JPG/PNG/GIF para PNG, reduzindo para caber em {@code maxSide} pontos e {@code maxBytes}. */
    public static Picture picture(byte[] data, int maxSide, int maxBytes) throws IOException {
        java.awt.image.BufferedImage img;
        try (var in = javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            var readers = javax.imageio.ImageIO.getImageReaders(in);
            if (!readers.hasNext()) throw new IOException("formato de imagem desconhecido");
            var reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > 12000 || h > 12000) throw new IOException("dimensões inválidas");
                var param = reader.getDefaultReadParam();
                int step = (int) Math.max(1, Math.max(w, h) / (maxSide * 2L));
                param.setSourceSubsampling(step, step, 0, 0);
                img = reader.read(0, param);
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException e) {
            throw new IOException("imagem inválida", e);
        }
        int side = maxSide;
        while (true) {
            float k = Math.min(1f, side / (float) Math.max(img.getWidth(), img.getHeight()));
            int w = Math.max(1, Math.round(img.getWidth() * k)), h = Math.max(1, Math.round(img.getHeight() * k));
            var out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g = out.createGraphics();
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(img, 0, 0, w, h, null);
            g.dispose();
            int color = edgeColor(out);
            if (gray(out)) {
                // Gravuras em preto e branco ficam bem menores em tons de cinza.
                var small = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++) {
                        int v = out.getRGB(x, y) >> 8 & 255;
                        v = Math.min(255, (v + 8) / 17 * 17);
                        small.setRGB(x, y, v << 16 | v << 8 | v);
                    }
                out = small;
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(out, "png", bytes)) throw new IOException("sem gravador de PNG");
            if (bytes.size() <= maxBytes || side < 128) {
                byte[] png = bytes.toByteArray();
                return new Picture(br.com.closelook.document.ImageStore.sha1(png), png, w, h, color);
            }
            side = side * 4 / 5;
        }
    }

    private static boolean gray(java.awt.image.BufferedImage i) {
        for (int y = 0; y < i.getHeight(); y += 3)
            for (int x = 0; x < i.getWidth(); x += 3) {
                int c = i.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                if (Math.abs(r - g) > 12 || Math.abs(g - b) > 12) return false;
            }
        return true;
    }

    private static int edgeColor(java.awt.image.BufferedImage img) {
        // a cor que mais aparece na borda (não a média, que fica turva quando há moldura, sombra ou texto)
        int w = img.getWidth(), h = img.getHeight(), mx = Math.max(1, w / 10), my = Math.max(1, h / 10);
        int[] n = new int[4096];
        long[][] sum = new long[4096][3];
        int best = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                if (x >= mx && x < w - mx && y >= my && y < h - my) continue;
                int c = img.getRGB(x, y), r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, k = r >> 4 << 8 | g >> 4 << 4 | b >> 4;
                sum[k][0] += r;
                sum[k][1] += g;
                sum[k][2] += b;
                if (++n[k] > n[best]) best = k;
            }
        int t = Math.max(1, n[best]);
        return (int) (sum[best][0] / t) << 16 | (int) (sum[best][1] / t) << 8 | (int) (sum[best][2] / t);
    }

}
