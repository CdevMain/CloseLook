package br.com.closelook.client.lab;

import br.com.closelook.item.SampleItem;
import br.com.closelook.lab.Reaction;
import br.com.closelook.lab.SlideItem;
import br.com.closelook.lab.Virus;
import br.com.closelook.world.Liquids;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * O que se vê em 3D no microscópio: moléculas (bolinhas para líquidos, cubos para comida, como no laudo), a dupla hélice
 * do DNA e os vírus. Medidas em unidades; a cena cabe num raio de uns 6.
 */
final class LabScene {
    private static final int BOND = 0x9A9078, STRAND = 0xB9AE92;
    private static final double GOLDEN = 2.399963;

    private LabScene() {
    }

    private static float[] p(double x, double y, double z) {
        return new float[]{(float) x, (float) y, (float) z};
    }

    private static float[] at(float[] a, float[] d, float t) {
        return new float[]{a[0] + d[0] * t, a[1] + d[1] * t, a[2] + d[2] * t};
    }

    private static float[] norm(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return p(x / l, y / l, z / l);
    }

    // ------------------------------------------------------------------ moléculas

    /** A química da lâmina e o estrago que os líquidos em contato já fizeram nela. */
    static void molecules(PixelCanvas g, SampleItem.Data d, List<SlideItem.Drop> contacts, long now, float clock) {
        int n = d.liquids().size();
        for (int i = 0; i < n; i++) {
            SampleItem.Liquid l = d.liquids().get(i);
            double a = Math.PI * 2 * i / Math.max(1, n) + 0.4;
            float off = n == 1 ? 0 : 3.2f, k = n == 1 ? 1.45f : n == 2 ? 0.9f : 0.72f;
            molecule(g, p(Math.cos(a) * off, n > 2 ? (i % 2 == 0 ? 1.1 : -1.1) : 0, Math.sin(a) * off), k, Liquids.colorCode(l.key()),
                    i == 0 && d.source().solid(), damage(Liquids.colorCode(l.key()), contacts, now), l.key().hashCode());
        }
        reagents(g, contacts, now, clock);
    }

    /** Anel dobrado de seis partes, com ligações simples e duplas alternadas e um ramo por parte. */
    private static void molecule(PixelCanvas g, float[] c, float k, int[] code, boolean square, float[] gone, int seed) {
        Random r = new Random(seed);
        int n = code.length;
        float[][] pos = new float[n][];
        for (int j = 0; j < n; j++) {
            double b = Math.PI * 2 * j / n;
            float drift = gone[j] * 2.4f, out = 1.65f * k + drift, up = (j % 2 == 0 ? 0.36f : -0.36f) * k * (1 + drift);
            pos[j] = p(c[0] + Math.cos(b) * out, c[1] + up, c[2] + Math.sin(b) * out);
        }
        int twist = r.nextInt(2);
        for (int j = 0; j < n; j++) {
            int next = (j + 1) % n;
            if (gone[j] < 0.25f && gone[next] < 0.25f) bond(g, pos[j], pos[next], k, j % 2 == twist);
            float left = 1 - gone[j];
            if (left <= 0.05f) continue;
            int rgb = Liquids.PALETTE[code[j]];
            atom(g, pos[j], 0.56f * k * left, rgb, square);
            if (left <= 0.4f) continue;
            // ramo para fora, alternando para cima e para baixo; metade deles com mais uma parte na ponta
            double b = Math.PI * 2 * j / n;
            float lift = (j % 2 == 0 ? 0.62f : -0.62f) + (r.nextFloat() - 0.5f) * 0.3f;
            float[] dir = norm(Math.cos(b), lift, Math.sin(b)), e = at(pos[j], dir, 1.2f * k);
            boolean more = r.nextInt(3) == 0;
            int soft = PixelCanvas.mix(rgb, 0xFFF6DC, 0.55f);
            if (gone[j] < 0.25f) g.rod(pos[j], e, 0.12f * k, 0.12f * k, BOND, false);
            atom(g, e, 0.3f * k * left, soft, square);
            if (more) {
                float[] f = at(e, norm(Math.cos(b + 0.9), -lift, Math.sin(b + 0.9)), 0.72f * k);
                if (gone[j] < 0.25f) g.rod(e, f, 0.09f * k, 0.09f * k, BOND, false);
                atom(g, f, 0.2f * k * left, soft, square);
            }
        }
    }

    private static void atom(PixelCanvas g, float[] at, float r, int rgb, boolean square) {
        if (square) g.box(at[0], at[1], at[2], r * 0.9f, rgb);
        else g.ball(at[0], at[1], at[2], r, rgb);
    }

    private static void bond(PixelCanvas g, float[] a, float[] b, float k, boolean twice) {
        if (!twice) {
            g.rod(a, b, 0.15f * k, 0.15f * k, BOND, false);
            return;
        }
        for (int s = -1; s <= 1; s += 2) {
            float up = s * 0.17f * k;
            g.rod(p(a[0], a[1] + up, a[2]), p(b[0], b[1] + up, b[2]), 0.095f * k, 0.095f * k, BOND, false);
        }
    }

    /** De 0 (inteira) a 1 (sumiu), para cada parte do código. */
    static float[] damage(int[] code, List<SlideItem.Drop> contacts, long now) {
        float[] out = new float[code.length];
        List<int[]> all = new ArrayList<>();
        float overall = 0;
        for (SlideItem.Drop r : contacts) {
            int[] rc = Liquids.colorCode(r.key());
            all.add(rc);
            float p = Reaction.progress(r.time(), now);
            boolean[] hit = Reaction.attacked(code, List.of(rc));
            int order = 0;
            for (int i = 0; i < code.length; i++) {
                if (!hit[i]) continue;
                // uma parte por vez
                float v = Math.max(0, Math.min(1, p * 1.5f - order * 0.1f));
                out[i] = Math.max(out[i], v);
                overall = Math.max(overall, p);
                order++;
            }
        }
        if (Reaction.outcome(code, all) == Reaction.Outcome.DESTROYED) {
            float fall = Math.max(0, (overall - 0.7f) / 0.3f);
            for (int i = 0; i < out.length; i++) out[i] = Math.max(out[i], fall);
        }
        return out;
    }

    /** O líquido pingado: bolinhas com as cores dele rodeando a amostra. */
    private static void reagents(PixelCanvas g, List<SlideItem.Drop> contacts, long now, float clock) {
        int i = 0;
        for (SlideItem.Drop r : contacts) {
            for (int c : Liquids.colorCode(r.key())) {
                double a = i * GOLDEN + clock * 0.012 * (i % 2 == 0 ? 1 : -1), tilt = Math.sin(i * 1.7) * 0.8;
                double rad = 4.1 - 0.9 * Reaction.progress(r.time(), now) + Math.sin(clock * 0.05 + i) * 0.2;
                g.ball((float) (Math.cos(a) * Math.cos(tilt) * rad), (float) (Math.sin(tilt) * rad), (float) (Math.sin(a) * Math.cos(tilt) * rad), 0.2f,
                        Liquids.PALETTE[c]);
                i++;
            }
        }
    }

    // ------------------------------------------------------------------ DNA

    private static final float RISE = 0.64f, TURN = 0.5984f, WIDE = 1.75f;

    private static float[] strand(double i, int n, double phase) {
        return p(Math.cos(i * TURN + phase) * WIDE, ((n - 1) / 2.0 - i) * RISE, Math.sin(i * TURN + phase) * WIDE);
    }

    /** Duas fitas lisas enroladas; em cada degrau, a letra da pessoa de um lado e o par dela (A-T, C-G) do outro. */
    static void helix(PixelCanvas g, String dna) {
        int n = dna.length();
        // o par fica um pouco fora do lado oposto, como no DNA de verdade (um sulco largo e um estreito)
        double other = Math.PI * 0.86;
        for (int s = 0; s < 2; s++) {
            double phase = s * other;
            float[] last = strand(-0.6, n, phase);
            g.ball(last[0], last[1], last[2], 0.17f, STRAND);
            int steps = (int) ((n + 0.2) * 5);
            for (int j = 1; j <= steps; j++) {
                float[] next = strand(-0.6 + (n + 0.2) * j / steps, n, phase);
                g.rod(last, next, 0.17f, 0.17f, STRAND, false);
                last = next;
            }
            g.ball(last[0], last[1], last[2], 0.17f, STRAND);
        }
        for (int i = 0; i < n; i++) {
            int letter = Liquids.LETTERS.indexOf(dna.charAt(i));
            if (letter < 0) continue;
            int pair = 3 - letter;
            float[] a = strand(i, n, 0), b = strand(i, n, other), mid = p((a[0] + b[0]) / 2, a[1], (a[2] + b[2]) / 2);
            float[] d = {(b[0] - a[0]), 0, (b[2] - a[2])};
            g.rod(a, at(mid, d, -0.015f), 0.19f, 0.19f, Liquids.LETTER_COLORS[letter], true);
            g.rod(at(mid, d, 0.015f), b, 0.19f, 0.19f, Liquids.LETTER_COLORS[pair], true);
            g.token(a[0], a[1], a[2], 0.36f, Liquids.LETTER_COLORS[letter], dna.charAt(i));
            g.ball(b[0], b[1], b[2], 0.3f, Liquids.LETTER_COLORS[pair]);
        }
    }

    // ------------------------------------------------------------------ vírus

    private static final float[][] ICO = new float[12][];
    private static final int[][] ICO_FACES = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
            {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};

    static {
        double t = (1 + Math.sqrt(5)) / 2;
        double[][] v = {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t}, {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}};
        for (int i = 0; i < 12; i++) ICO[i] = norm(v[i][0], v[i][1], v[i][2]);
    }

    static void virus(PixelCanvas g, Virus v, List<SlideItem.Drop> contacts, long now, float clock) {
        float[] gone = damage(v.code(), contacts, now);
        float bodyGone = Math.max(gone[0], Math.max(gone[1], gone[2])), spotGone = Math.max(gone[3], gone[4]), spikeGone = gone[5];
        float breath = 1 + (float) Math.sin(clock * 0.06) * 0.012f;
        body(g, v.shape(), Liquids.PALETTE[v.body()], Liquids.PALETTE[v.spots()], bodyGone, spotGone, breath);
        Random r = new Random(v.shape().ordinal() * 31L + 7);
        String dna = v.dna();
        int rgb = Liquids.PALETTE[v.spikes()];
        for (int i = 0; i < v.count(); i++) {
            float keep = left(spikeGone, r.nextFloat());
            if (keep < 0.05f) continue;
            float[][] a = anchor(v.shape(), i, v.count());
            // sem o corpo, as pontas se soltam
            float[] from = at(p(a[0][0] * breath, a[0][1] * breath, a[0][2] * breath), a[1], bodyGone * 1.6f);
            char letter = i < v.count() / 2 && i < dna.length() ? dna.charAt(i) : 0;
            float sway = (float) Math.sin(clock * 0.05 + i * 1.9) * 0.07f;
            if (v.shape() == Virus.Shape.PHAGE) leg(g, from, a[1], v.length(), rgb, letter, keep, sway);
            else spike(g, from, a[1], v.length(), rgb, letter, keep, sway);
        }
        reagents(g, contacts, now, clock);
    }

    /** Ponta: base arredondada, haste com anéis e, no fim, a letra da assinatura ou uma bolinha. */
    private static void spike(PixelCanvas g, float[] from, float[] dir, int length, int rgb, char letter, float keep, float sway) {
        float len = 0.45f + length * 0.42f;
        float[] d = norm(dir[0] + sway, dir[1], dir[2] - sway), end = at(from, d, len);
        g.ball(from[0], from[1], from[2], 0.27f * keep, rgb);
        g.rod(from, end, 0.13f * keep, 0.1f * keep, PixelCanvas.mix(rgb, 0x2A1E40, 0.16f), false);
        for (int j = 1; j <= length; j++) {
            float[] b = at(from, d, len * j / (length + 1));
            g.ball(b[0], b[1], b[2], 0.18f * keep, rgb);
        }
        tip(g, end, rgb, letter, keep);
    }

    /** Perna do fago: sobe até o joelho e desce até o pé. */
    private static void leg(PixelCanvas g, float[] from, float[] dir, int length, int rgb, char letter, float keep, float sway) {
        float reach = 0.8f + length * 0.16f;
        float[] knee = p(from[0] + dir[0] * reach, from[1] + 0.75 + length * 0.14, from[2] + dir[2] * reach);
        float[] foot = p(from[0] + dir[0] * (reach * 1.85 + sway), from[1] - 0.7 - length * 0.08, from[2] + dir[2] * (reach * 1.85 + sway));
        int dark = PixelCanvas.mix(rgb, 0x2A1E40, 0.16f);
        g.rod(from, knee, 0.15f * keep, 0.13f * keep, dark, false);
        g.rod(knee, foot, 0.13f * keep, 0.1f * keep, dark, false);
        g.ball(knee[0], knee[1], knee[2], 0.22f * keep, rgb);
        tip(g, foot, rgb, letter, keep);
    }

    private static void tip(PixelCanvas g, float[] at, int rgb, char letter, float keep) {
        if (letter != 0) g.token(at[0], at[1], at[2], 0.37f * keep, Liquids.LETTER_COLORS[Math.max(0, Liquids.LETTERS.indexOf(letter))], letter);
        else g.ball(at[0], at[1], at[2], 0.3f * keep, PixelCanvas.mix(rgb, 0xFFF6DC, 0.5f));
    }

    /** Onde nasce a ponta i e para que lado ela vai. */
    private static float[][] anchor(Virus.Shape s, int i, int count) {
        double y = 1 - 2 * (i + 0.5) / count, rad = Math.sqrt(1 - y * y), a = i * GOLDEN;
        float[] d = p(Math.cos(a) * rad, y, Math.sin(a) * rad), zero = {0, 0, 0};
        double around = Math.PI * 2 * i / count;
        return switch (s) {
            case CUBE -> new float[][]{at(zero, d, 1.46f / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])))), d};
            case SPHERE -> new float[][]{at(zero, d, 1.92f), d};
            case STAR -> new float[][]{at(zero, d, 1.2f), d};
            case RING -> {
                double tilt = i % 2 == 0 ? 0.55 : -0.55;
                float[] o = norm(Math.cos(around), tilt, Math.sin(around));
                yield new float[][]{p(Math.cos(around) * 2.3 + o[0] * 0.6, o[1] * 0.6, Math.sin(around) * 2.3 + o[2] * 0.6), o};
            }
            case HELIX -> new float[][]{p(Math.cos(a) * 1.35, y * 2.5, Math.sin(a) * 1.35), norm(Math.cos(a), y * 0.35, Math.sin(a))};
            case CRYSTAL -> new float[][]{at(zero, d, (float) (1 / (rad / 1.4 + Math.abs(y) / 2.7))), d};
            case PHAGE -> new float[][]{p(Math.cos(around) * 0.7, -1.95, Math.sin(around) * 0.7), p(Math.cos(around), 0, Math.sin(around))};
        };
    }

    private static void body(PixelCanvas g, Virus.Shape s, int rgb, int spot, float bodyGone, float spotGone, float k) {
        Random r = new Random(s.ordinal() * 17L + 3);
        int dark = PixelCanvas.mix(rgb, 0x2A1E40, 0.3f);
        float core = left(bodyGone, 0.9f);
        switch (s) {
            case CUBE -> {
                g.box(0, 0, 0, 1.2f * k * core, dark);
                for (int x = -1; x <= 1; x++)
                    for (int y = -1; y <= 1; y++)
                        for (int z = -1; z <= 1; z++) {
                            int axes = Math.abs(x) + Math.abs(y) + Math.abs(z);
                            if (axes == 0) continue;
                            // o meio de cada face é a mancha, um pouco saltada
                            boolean mark = axes == 1;
                            float keep = left(mark ? spotGone : bodyGone, r.nextFloat()), out = (mark ? 1.06f : 0.97f) * k;
                            g.box(x * out, y * out, z * out, 0.48f * keep, mark ? spot : rgb);
                        }
            }
            case SPHERE -> {
                g.ball(0, 0, 0, 1.85f * k * core, rgb);
                for (float[] v : ICO) g.ball(v[0] * 1.5f * k, v[1] * 1.5f * k, v[2] * 1.5f * k, 0.62f * left(spotGone, r.nextFloat()), spot);
                for (int[] f : ICO_FACES) {
                    float[] c = norm(ICO[f[0]][0] + ICO[f[1]][0] + ICO[f[2]][0], ICO[f[0]][1] + ICO[f[1]][1] + ICO[f[2]][1], ICO[f[0]][2] + ICO[f[1]][2] + ICO[f[2]][2]);
                    g.ball(c[0] * 1.78f * k, c[1] * 1.78f * k, c[2] * 1.78f * k, 0.24f * left(bodyGone, r.nextFloat()), rgb);
                }
            }
            case STAR -> {
                g.ball(0, 0, 0, 1.2f * k * core, dark);
                for (int x = -1; x <= 1; x++)
                    for (int y = -1; y <= 1; y++)
                        for (int z = -1; z <= 1; z++) {
                            int axes = Math.abs(x) + Math.abs(y) + Math.abs(z);
                            if (axes != 1 && axes != 3) continue;
                            float[] d = norm(x, y, z);
                            float keep = left(axes == 1 ? bodyGone : spotGone, r.nextFloat());
                            spire(g, d, 0.55f, (axes == 1 ? 3.0f : 2.2f) * k * keep, (axes == 1 ? 0.82f : 0.66f) * keep, axes == 1 ? rgb : spot);
                        }
            }
            case RING -> {
                int around = 64, tube = 16;
                float[] keep = new float[8];
                for (int i = 0; i < 8; i++) keep[i] = left(i % 2 == 0 ? bodyGone : spotGone, r.nextFloat());
                for (int i = 0; i < around; i++) {
                    int part = i / 8;
                    if (keep[part] < 0.05f) continue;
                    for (int j = 0; j < tube; j++) {
                        float[][] q = new float[4][], w = new float[4][];
                        int[][] ij = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                        for (int c = 0; c < 4; c++) {
                            double a = Math.PI * 2 * ij[c][0] / around, b = Math.PI * 2 * ij[c][1] / tube, t = 0.66 * keep[part];
                            w[c] = p(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b));
                            q[c] = p((Math.cos(a) * 2.3 + w[c][0] * t) * k, w[c][1] * t * k, (Math.sin(a) * 2.3 + w[c][2] * t) * k);
                        }
                        g.smooth(q, w, part % 2 == 0 ? rgb : spot);
                    }
                }
                // emendas entre os gomos
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    float t = Math.min(keep[i], keep[(i + 7) % 8]);
                    float[] c = p(Math.cos(a) * 2.3 * k, 0, Math.sin(a) * 2.3 * k), d = p(-Math.sin(a) * 0.09, 0, Math.cos(a) * 0.09);
                    if (t > 0.05f) g.rod(at(c, d, -1), at(c, d, 1), 0.74f * t, 0.74f * t, dark, true);
                }
            }
            case HELIX -> {
                g.rod(p(0, 2.5 * k, 0), p(0, -2.5 * k, 0), 0.8f * core, 0.85f * core, dark, true);
                int n = 78;
                for (int i = 0; i < n; i++) {
                    double a = Math.PI * 2 * i / 13.0;
                    boolean mark = i % 13 % 4 == 1;
                    float keep = left(mark ? spotGone : bodyGone, r.nextFloat());
                    g.ball((float) Math.cos(a) * 1.02f * k, (2.7f - 5.4f * i / (n - 1)) * k, (float) Math.sin(a) * 1.02f * k, 0.46f * keep, mark ? spot : rgb);
                }
            }
            case CRYSTAL -> {
                gem(g, new float[]{0, 0, 0}, p(0, 1, 0), 1.25f * core * k, 2.85f * core * k, rgb);
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI * 2 * i / 6 + 0.5;
                    float keep = left(spotGone, r.nextFloat()), up = i % 2 == 0 ? 0.6f : -0.6f;
                    float[] d = norm(Math.cos(a), up, Math.sin(a));
                    gem(g, at(new float[]{0, 0, 0}, d, 1.15f), d, 0.48f * keep, 1.25f * keep * k, spot);
                }
            }
            case PHAGE -> {
                float head = left(bodyGone, r.nextFloat() * 0.5f + 0.5f) * k;
                if (head > 0.05f) for (int[] f : ICO_FACES) {
                    float[][] q = new float[3][];
                    for (int i = 0; i < 3; i++) q[i] = p(ICO[f[i]][0] * 1.45 * head, 2.05 + ICO[f[i]][1] * 1.7 * head, ICO[f[i]][2] * 1.45 * head);
                    g.facet(q[0], q[1], q[2], p(0, 2.05, 0), rgb);
                }
                for (float[] v : ICO) g.ball(v[0] * 1.42f * k, 2.05f + v[1] * 1.67f * k, v[2] * 1.42f * k, 0.24f * left(spotGone, r.nextFloat()), spot);
                float neck = left(spotGone, r.nextFloat());
                g.rod(p(0, 0.45, 0), p(0, 0.25, 0), 0.72f * neck, 0.72f * neck, spot, true);
                g.rod(p(0, 0.5, 0), p(0, -1.9, 0), 0.34f * core, 0.34f * core, dark, true);
                for (int i = 0; i < 6; i++) {
                    float keep = left(bodyGone, r.nextFloat()), y = 0.1f - i * 0.33f;
                    g.rod(p(0, y, 0), p(0, y - 0.24, 0), 0.5f * keep, 0.5f * keep, rgb, true);
                }
                float plate = left(spotGone, r.nextFloat());
                g.rod(p(0, -1.85, 0), p(0, -2.1, 0), 0.82f * plate, 0.82f * plate, spot, true);
            }
        }
    }

    /** Pirâmide de quatro lados apontando para fora. */
    private static void spire(PixelCanvas g, float[] d, float from, float to, float wide, int rgb) {
        if (to <= from || wide < 0.03f) return;
        float[] u = Math.abs(d[1]) > 0.9f ? p(1, 0, 0) : norm(-d[2], 0, d[0]);
        float[] w = {d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]}, zero = {0, 0, 0}, top = at(zero, d, to), base = at(zero, d, from);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 2 * i, b = Math.PI / 2 * (i + 1);
            g.facet(at(at(base, u, (float) Math.cos(a) * wide), w, (float) Math.sin(a) * wide), at(at(base, u, (float) Math.cos(b) * wide), w, (float) Math.sin(b) * wide),
                    top, base, rgb);
        }
    }

    /** Cristal de seis lados, com as duas pontas. */
    private static void gem(PixelCanvas g, float[] c, float[] d, float wide, float tall, int rgb) {
        if (wide < 0.03f) return;
        float[] u = Math.abs(d[1]) > 0.9f ? p(1, 0, 0) : norm(-d[2], 0, d[0]);
        float[] w = {d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]};
        float[] top = at(c, d, tall), low = at(c, d, -tall), hi = at(c, d, tall * 0.42f), lo = at(c, d, -tall * 0.42f);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i, b = Math.PI / 3 * (i + 1);
            float ca = (float) Math.cos(a) * wide, sa = (float) Math.sin(a) * wide, cb = (float) Math.cos(b) * wide, sb = (float) Math.sin(b) * wide;
            float[] h1 = at(at(hi, u, ca), w, sa), h2 = at(at(hi, u, cb), w, sb), l1 = at(at(lo, u, ca), w, sa), l2 = at(at(lo, u, cb), w, sb);
            g.facet(h1, h2, top, c, rgb);
            g.facet(l1, l2, low, c, rgb);
            g.facet(h1, h2, l1, c, rgb);
            g.facet(h2, l2, l1, c, rgb);
        }
    }

    /** Quanto sobra de um pedaço que some num momento próprio ({@code when}) da reação. */
    private static float left(float gone, float when) {
        return gone <= 0 ? 1 : Math.max(0, Math.min(1, 1 - (gone * 1.25f - when) / 0.25f));
    }
}
