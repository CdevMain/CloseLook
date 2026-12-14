package br.com.closelook.client.lab;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Quadro redondo do microscópio, desenhado pixel a pixel: esferas, hastes, cubos e facetas com luz em tons definidos
 * (como pixel art), contorno de um pixel, sombra no fundo, letras sempre alinhadas à grade e a borda do campo sumindo no
 * escuro numa curva suave. Não depende do jogo: recebe medidas do modelo e devolve as cores em {@link #rgb}.
 */
final class PixelCanvas {
    static final int DARK = 0x050505;
    private static final float EMPTY = -1e9f;
    /** Luz do alto, à esquerda, e o meio-vetor do brilho. */
    private static final float LX = -0.46f, LY = 0.66f, LZ = 0.594f;
    private static final float HX = -0.2576f, HY = 0.3697f, HZ = 0.8927f;
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    final int size;
    final int[] rgb;
    private final int[] field;
    private final float[] depth, veil;
    private final float mid;
    private float scale = 1;
    private final float[] m = new float[9];
    private final Map<Integer, int[]> ramps = new HashMap<>();

    PixelCanvas(int size) {
        this.size = size;
        rgb = new int[size * size];
        field = new int[size * size];
        depth = new float[size * size];
        veil = new float[size * size];
        mid = size / 2f;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                float dx = (x + 0.5f - mid) / mid, dy = (y + 0.5f - mid) / mid;
                float r = (float) Math.sqrt(dx * dx + dy * dy);
                // O claro também cai em curva, mais forte só perto da borda.
                field[y * size + x] = mix(0xFAF4DC, 0xDCCB9C, Math.min(1, r * r * r));
                veil[y * size + x] = veil(r);
            }
    }

    /** Quanto a borda já escureceu a uma distância do centro (0 a 1): nada até 68% do raio, e daí numa curva em S. */
    static float veil(float r) {
        float t = Math.max(0, Math.min(1, (r - 0.68f) / 0.32f));
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    void begin(float yaw, float pitch, float pixelsPerUnit) {
        System.arraycopy(field, 0, rgb, 0, rgb.length);
        Arrays.fill(depth, EMPTY);
        scale = pixelsPerUnit;
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw), cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        m[0] = cy;
        m[1] = 0;
        m[2] = sy;
        m[3] = sp * sy;
        m[4] = cp;
        m[5] = -sp * cy;
        m[6] = -cp * sy;
        m[7] = sp;
        m[8] = cp * cy;
    }

    // ------------------------------------------------------------------ cores

    static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t), g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t),
                c = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | c;
    }

    /** Sete tons de uma cor: sombras puxadas para o roxo, luzes para o creme. */
    private int[] ramp(int color) {
        return ramps.computeIfAbsent(color & 0xFFFFFF, c -> new int[]{mix(c, 0x1E1636, 0.66f), mix(c, 0x241A3E, 0.46f), mix(c, 0x2A1E40, 0.24f), c,
                mix(c, 0xFFF6D8, 0.2f), mix(c, 0xFFF8E0, 0.44f), mix(c, 0xFFFFFF, 0.82f)});
    }

    private int shade(int[] ramp, int x, int y, float nx, float ny, float nz, boolean gloss) {
        float d = nx * LX + ny * LY + nz * LZ;
        float l = 0.2f + 0.8f * Math.max(0, (d + 0.25f) / 1.25f);
        int i = (int) Math.floor(l * 5f + (BAYER[(y & 3) * 4 + (x & 3)] - 7.5f) / 16f * 0.34f);
        i = Math.max(0, Math.min(4, i));
        if (gloss) {
            float s = nx * HX + ny * HY + nz * HZ;
            if (s > 0.986f) i = 6;
            else if (s > 0.955f) i = 5;
        }
        return ramp[i];
    }

    private void set(int x, int y, float z, int color) {
        int i = y * size + x;
        if (z <= depth[i]) return;
        depth[i] = z;
        rgb[i] = color;
    }

    // ------------------------------------------------------------------ formas

    private float[] turn(float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    void ball(float x, float y, float z, float r, int color) {
        if (r <= 0.01f) return;
        float[] c = turn(x, y, z);
        float sx = mid + c[0] * scale, sy = mid - c[1] * scale, pr = Math.max(0.8f, r * scale);
        int[] ramp = ramp(color);
        int x0 = Math.max(0, (int) Math.floor(sx - pr)), x1 = Math.min(size - 1, (int) Math.ceil(sx + pr));
        int y0 = Math.max(0, (int) Math.floor(sy - pr)), y1 = Math.min(size - 1, (int) Math.ceil(sy + pr));
        for (int py = y0; py <= y1; py++)
            for (int px = x0; px <= x1; px++) {
                float nx = (px + 0.5f - sx) / pr, ny = -(py + 0.5f - sy) / pr, q = nx * nx + ny * ny;
                if (q > 1) continue;
                float nz = (float) Math.sqrt(1 - q);
                set(px, py, c[2] + nz * r, shade(ramp, px, py, nx, ny, nz, true));
            }
    }

    /** Haste redonda de a até b, afinando se os raios forem diferentes; {@code cap} fecha as pontas com um disco. */
    void rod(float[] a, float[] b, float ra, float rb, int color, boolean cap) {
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f || ra <= 0.005f && rb <= 0.005f) return;
        dx /= len;
        dy /= len;
        dz /= len;
        // base perpendicular
        float ux = Math.abs(dy) < 0.9f ? -dz : 0, uy = Math.abs(dy) < 0.9f ? 0 : dz, uz = Math.abs(dy) < 0.9f ? dx : -dy;
        float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul;
        uy /= ul;
        uz /= ul;
        float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;
        int n = Math.max(8, Math.min(24, (int) (Math.max(ra, rb) * scale * 1.5f)));
        float slope = (ra - rb) / len;
        float[][] lo = new float[n][], hi = new float[n][], nn = new float[n][];
        for (int i = 0; i < n; i++) {
            double t = Math.PI * 2 * i / n;
            float c = (float) Math.cos(t), s = (float) Math.sin(t), ox = ux * c + vx * s, oy = uy * c + vy * s, oz = uz * c + vz * s;
            lo[i] = turn(a[0] + ox * ra, a[1] + oy * ra, a[2] + oz * ra);
            hi[i] = turn(b[0] + ox * rb, b[1] + oy * rb, b[2] + oz * rb);
            nn[i] = turn(ox + dx * slope, oy + dy * slope, oz + dz * slope);
        }
        int[] ramp = ramp(color);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            tri(lo[i], lo[j], hi[j], nn[i], nn[j], nn[j], ramp, false);
            tri(lo[i], hi[j], hi[i], nn[i], nn[j], nn[i], ramp, false);
        }
        if (!cap) return;
        float[] ca = turn(a[0], a[1], a[2]), cb = turn(b[0], b[1], b[2]), na = turn(-dx, -dy, -dz), nb = turn(dx, dy, dz);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            tri(ca, lo[i], lo[j], na, na, na, ramp, false);
            tri(cb, hi[i], hi[j], nb, nb, nb, ramp, false);
        }
    }

    /** Cubo de cantos chanfrados, alinhado aos eixos do modelo. */
    void box(float x, float y, float z, float half, int color) {
        if (half <= 0.02f) return;
        float in = half * 0.78f;
        int[] ramp = ramp(color);
        for (int axis = 0; axis < 3; axis++)
            for (int s = -1; s <= 1; s += 2) {
                float[][] q = new float[4][];
                int[][] uv = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
                for (int i = 0; i < 4; i++) q[i] = corner(x, y, z, axis, s * half, uv[i][0] * in, uv[i][1] * in);
                float[] n = unit(axis, s);
                quad(q, n, n, n, n, ramp);
                // chanfro com cada face vizinha (só as de índice maior, para não repetir)
                for (int other = axis + 1; other < 3; other++)
                    for (int t = -1; t <= 1; t += 2) {
                        int third = 3 - axis - other;
                        float[] n2 = unit(other, t), e = {0, 0, 0}, f = {0, 0, 0}, g = {0, 0, 0}, h = {0, 0, 0};
                        for (float[] p : new float[][]{e, f}) {
                            p[axis] = s * half;
                            p[other] = t * in;
                        }
                        for (float[] p : new float[][]{g, h}) {
                            p[axis] = s * in;
                            p[other] = t * half;
                        }
                        e[third] = h[third] = -in;
                        f[third] = g[third] = in;
                        float[][] w = {turn(x + e[0], y + e[1], z + e[2]), turn(x + f[0], y + f[1], z + f[2]), turn(x + g[0], y + g[1], z + g[2]),
                                turn(x + h[0], y + h[1], z + h[2])};
                        float[] flat = {n[0] + n2[0], n[1] + n2[1], n[2] + n2[2]};
                        quad(w, flat, flat, flat, flat, ramp);
                    }
            }
        for (int a = -1; a <= 1; a += 2)
            for (int b = -1; b <= 1; b += 2)
                for (int c = -1; c <= 1; c += 2) {
                    float[] n = turn(a, b, c);
                    tri(turn(x + a * half, y + b * in, z + c * in), turn(x + a * in, y + b * half, z + c * in), turn(x + a * in, y + b * in, z + c * half), n, n, n, ramp, false);
                }
    }

    private float[] corner(float x, float y, float z, int axis, float d, float u, float v) {
        return axis == 0 ? turn(x + d, y + u, z + v) : axis == 1 ? turn(x + u, y + d, z + v) : turn(x + u, y + v, z + d);
    }

    private float[] unit(int axis, int s) {
        return turn(axis == 0 ? s : 0, axis == 1 ? s : 0, axis == 2 ? s : 0);
    }

    /** Faceta reta; o lado de fora é o que aponta para longe de {@code from}. */
    void facet(float[] a, float[] b, float[] c, float[] from, int color) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        float out = nx * ((a[0] + b[0] + c[0]) / 3 - from[0]) + ny * ((a[1] + b[1] + c[1]) / 3 - from[1]) + nz * ((a[2] + b[2] + c[2]) / 3 - from[2]);
        float[] n = out < 0 ? turn(-nx, -ny, -nz) : turn(nx, ny, nz);
        tri(turn(a[0], a[1], a[2]), turn(b[0], b[1], b[2]), turn(c[0], c[1], c[2]), n, n, n, ramp(color), false);
    }

    /** Superfície lisa de quatro cantos, com a normal de cada um. */
    void smooth(float[][] p, float[][] n, int color) {
        float[][] q = new float[4][], w = new float[4][];
        for (int i = 0; i < 4; i++) {
            q[i] = turn(p[i][0], p[i][1], p[i][2]);
            w[i] = turn(n[i][0], n[i][1], n[i][2]);
        }
        int[] ramp = ramp(color);
        tri(q[0], q[1], q[2], w[0], w[1], w[2], ramp, true);
        tri(q[0], q[2], q[3], w[0], w[2], w[3], ramp, true);
    }

    private void quad(float[][] q, float[] a, float[] b, float[] c, float[] d, int[] ramp) {
        tri(q[0], q[1], q[2], a, b, c, ramp, false);
        tri(q[0], q[2], q[3], a, c, d, ramp, false);
    }

    private void tri(float[] a, float[] b, float[] c, float[] na, float[] nb, float[] nc, int[] ramp, boolean gloss) {
        if (na[2] <= 0 && nb[2] <= 0 && nc[2] <= 0) return;
        float ax = mid + a[0] * scale, ay = mid - a[1] * scale, bx = mid + b[0] * scale, by = mid - b[1] * scale, cx = mid + c[0] * scale, cy = mid - c[1] * scale;
        float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-5f) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx)) - 0.5f)), x1 = Math.min(size - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy)) - 0.5f)), y1 = Math.min(size - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
        float e = -1e-4f;
        for (int py = y0; py <= y1; py++)
            for (int px = x0; px <= x1; px++) {
                float qx = px + 0.5f, qy = py + 0.5f;
                float w0 = ((bx - qx) * (cy - qy) - (by - qy) * (cx - qx)) / area, w1 = ((cx - qx) * (ay - qy) - (cy - qy) * (ax - qx)) / area, w2 = 1 - w0 - w1;
                if (w0 < e || w1 < e || w2 < e) continue;
                float nx = na[0] * w0 + nb[0] * w1 + nc[0] * w2, ny = na[1] * w0 + nb[1] * w1 + nc[1] * w2, nz = na[2] * w0 + nb[2] * w1 + nc[2] * w2;
                float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                set(px, py, a[2] * w0 + b[2] * w1 + c[2] * w2, shade(ramp, px, py, nx / l, ny / l, nz / l, gloss));
            }
    }

    // ------------------------------------------------------------------ letras

    private static final Map<Character, String[]> GLYPHS = Map.of(
            'A', new String[]{" ### ", "#   #", "#   #", "#####", "#   #", "#   #", "#   #"},
            'C', new String[]{" ### ", "#   #", "#    ", "#    ", "#    ", "#   #", " ### "},
            'G', new String[]{" ### ", "#   #", "#    ", "# ###", "#   #", "#   #", " ### "},
            'T', new String[]{"#####", "  #  ", "  #  ", "  #  ", "  #  ", "  #  ", "  #  "});
    static final String[] RING = {" ### ", "#   #", "#   #", "#   #", " ### "}, SQUARE = {"#####", "#   #", "#   #", "#   #", "#####"}, DOT = {"##", "##"},
            SPECK = {"#"}, ROD = {"#  ", " # ", "  #"};

    static String[] glyph(char c) {
        return GLYPHS.get(c);
    }

    /** Peça com letra: quadrado sempre de frente para quem olha, com bisel de um pixel e a letra centrada na grade. */
    void token(float x, float y, float z, float half, int color, char letter) {
        String[] g = GLYPHS.get(letter);
        if (half <= 0.05f || g == null) return;
        float[] c = turn(x, y, z);
        // lado ímpar (a letra tem 5 de largura) e nunca menor que a letra com folga
        int side = Math.round(half * 2 * scale);
        side = side % 2 == 0 ? side + 1 : side;
        boolean legible = side >= 9;
        int left = Math.round(mid + c[0] * scale - side / 2f), top = Math.round(mid - c[1] * scale - side / 2f);
        int[] ramp = ramp(color);
        float front = c[2] + half;
        int bevel = side >= 21 ? 2 : 1;
        for (int py = 0; py < side; py++)
            for (int px = 0; px < side; px++) {
                boolean cx = px == 0 || px == side - 1, cy = py == 0 || py == side - 1;
                if (cx && cy || left + px < 0 || top + py < 0 || left + px >= size || top + py >= size) continue;
                boolean lit = px <= bevel || py <= bevel, low = px >= side - 1 - bevel || py >= side - 1 - bevel;
                int col = cx || cy ? mix(ramp[0], 0, 0.25f) : low ? ramp[2] : lit ? ramp[5] : ramp[3];
                set(left + px, top + py, front, col);
            }
        if (!legible) return;
        int k = Math.max(1, (side - 4) / 9), gx = left + (side - 5 * k) / 2, gy = top + (side - 7 * k) / 2;
        for (int r = 0; r < 7; r++)
            for (int q = 0; q < 5; q++) {
                if (g[r].charAt(q) != '#') continue;
                for (int i = 0; i < k * k; i++) {
                    int px = gx + q * k + i % k, py = gy + r * k + i / k;
                    if (px >= 0 && py >= 0 && px < size && py < size) set(px, py, front + 0.001f, 0x17130F);
                }
            }
    }

    /** Sujeirinha do fundo, em pixels do quadro (o centro é 0,0). */
    void speck(int x, int y, String[] shape, float alpha) {
        int left = (int) mid + x - shape[0].length() / 2, top = (int) mid + y - shape.length / 2;
        for (int r = 0; r < shape.length; r++)
            for (int c = 0; c < shape[r].length(); c++) {
                int px = left + c, py = top + r;
                if (shape[r].charAt(c) != '#' || px < 0 || py < 0 || px >= size || py >= size) continue;
                rgb[py * size + px] = mix(rgb[py * size + px], 0x6B5C38, alpha);
            }
    }

    // ------------------------------------------------------------------ acabamento

    /** Sombra no fundo, névoa de distância, contornos e a borda escura. */
    void finish() {
        int sx = Math.max(2, size / 60), sy = Math.max(3, size / 38);
        float step = Math.max(0.16f, 3.2f / scale);
        for (int y = size - 1; y >= 0; y--)
            for (int x = size - 1; x >= 0; x--) {
                int i = y * size + x;
                float d = depth[i];
                if (veil[i] >= 1) {
                    rgb[i] = DARK;
                    continue;
                }
                int c = rgb[i];
                if (d == EMPTY) {
                    if (x >= sx && y >= sy && depth[i - sy * size - sx] != EMPTY) c = mix(c, 0x8A7440, 0.26f);
                } else {
                    float low = Math.min(Math.min(at(x - 1, y), at(x + 1, y)), Math.min(at(x, y - 1), at(x, y + 1)));
                    if (low == EMPTY) c = mix(c, 0x120C1C, 0.66f);
                    else if (low < d - step) c = mix(c, 0x120C1C, 0.42f);
                    // longe: some um pouco no claro do campo, em quatro degraus
                    float fog = (float) Math.floor(Math.max(0, Math.min(1, (0.5f - d) / 5f)) * 4) / 4;
                    if (fog > 0) c = mix(c, 0xEADFBA, fog * 0.34f);
                }
                rgb[i] = veil[i] > 0 ? mix(c, DARK, veil[i]) : c;
            }
    }

    private float at(int x, int y) {
        return x < 0 || y < 0 || x >= size || y >= size ? 0 : depth[y * size + x];
    }
}
