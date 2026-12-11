package br.com.closelook.world;

import br.com.closelook.document.DocumentType;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * Empilhamento no chão (comum a servidor e cliente): papéis são quase planos; livros têm espessura, e três
 * livros somam um pixel (1/16 de bloco). A altura total define a área clicável da pilha.
 */
public final class PileLayout {
    public static final float PAPER = 0.0065f;
    public static final float BOOK = 1f / 48f;
    /** Largura da área clicável: cobre papéis girados e deslocados em qualquer direção. */
    public static final float WIDTH = 1.0f;

    private PileLayout() {
    }

    public static boolean isBook(CompoundTag sheet) {
        return DocumentType.BOOK.name().equals(sheet.getString("type"));
    }

    /** Carta: envelope com 1 pixel de altura. */
    public static final float LETTER = 1f / 16f;

    public static boolean isLetter(CompoundTag sheet) {
        return sheet.getString("type").startsWith("LETTER");
    }

    public static float thickness(CompoundTag sheet) {
        return isBook(sheet) ? BOOK : isLetter(sheet) ? LETTER : PAPER;
    }

    /** Altura da base de cada folha, de baixo para cima; a última posição é a altura total. */
    public static float[] bases(List<CompoundTag> sheets) {
        float[] out = new float[sheets.size() + 1];
        float y = 0;
        for (int i = 0; i < sheets.size(); i++) {
            out[i] = y;
            y += thickness(sheets.get(i));
        }
        out[sheets.size()] = y;
        return out;
    }

    public static float hitHeight(List<CompoundTag> sheets) {
        return Math.max(0.1f, bases(sheets)[sheets.size()] + 0.05f);
    }

    /** Posição de cada folha na pilha (a mesma conta do desenho): {deslocamento x, z, giro em graus, altura}. */
    public static float[] place(List<CompoundTag> sheets, float[] bases, int i) {
        CompoundTag s = sheets.get(i);
        java.util.Random rnd = new java.util.Random(s.getInt("seed"));
        float rot = (rnd.nextFloat() - 0.5f) * 50f;
        float ox = (rnd.nextFloat() - 0.5f) * 0.18f, oz = (rnd.nextFloat() - 0.5f) * 0.18f;
        boolean book = isBook(s);
        if (isLetter(s)) return new float[]{ox, oz, rot, bases[i] + thickness(s) + 0.001f};
        return book ? new float[]{ox * 0.5f, oz * 0.5f, rot * 0.4f, bases[i] + thickness(s) + 0.001f}
                : new float[]{ox, oz, rot, bases[i] + 0.003f};
    }

    /** Escala dos papéis desenhados no chão. */
    public static final float SCALE = 0.8f;

    /** Quatro cantos da folha {@code i} no mundo, como os papéis da parede; {@code pad} alarga o contorno. */
    public static net.minecraft.world.phys.Vec3[] corners(net.minecraft.world.phys.Vec3 origin, float yRot, List<CompoundTag> sheets,
                                                          int i, float pad) {
        float[] bases = bases(sheets), pl = place(sheets, bases, i);
        CompoundTag s = sheets.get(i);
        float[] size = WallLayout.size(s.getString("type"), s.getByte("notes"));
        float hw = size[0] * SCALE / 2 + pad, hh = size[1] * SCALE / 2 + pad;
        net.minecraft.world.phys.Vec3[] out = new net.minecraft.world.phys.Vec3[4];
        float[][] local = {{-hw, -hh}, {hw, -hh}, {hw, hh}, {-hw, hh}};
        double a = Math.toRadians(pl[2]), b = Math.toRadians(-yRot);
        for (int k = 0; k < 4; k++) {
            // giro da folha (Y) e depois o giro da pilha, como em DocumentPileRenderer
            double x = local[k][0] * Math.cos(a) + local[k][1] * Math.sin(a);
            double z = -local[k][0] * Math.sin(a) + local[k][1] * Math.cos(a);
            x += pl[0];
            z += pl[1];
            double wx = x * Math.cos(b) + z * Math.sin(b);
            double wz = -x * Math.sin(b) + z * Math.cos(b);
            out[k] = origin.add(wx, pl[3], wz);
        }
        return out;
    }

    /** Folha olhada (a de cima ganha), ou -1. */
    public static int pick(net.minecraft.world.phys.Vec3 eye, net.minecraft.world.phys.Vec3 dir, net.minecraft.world.phys.Vec3 origin,
                           float yRot, List<CompoundTag> sheets, double maxDist) {
        int best = -1;
        double bestT = maxDist;
        for (int i = sheets.size() - 1; i >= 0; i--) {
            double t = WallLayout.rayHit(eye, dir, corners(origin, yRot, sheets, i, 0.01f));
            if (!Double.isNaN(t) && t < bestT - 1e-4) {
                bestT = t;
                best = i;
            }
        }
        return best;
    }

    /** Largura da área clicável: só o que os papéis ocupam (nota pequena, página grande), em qualquer giro da pilha. */
    public static float hitWidth(List<CompoundTag> sheets) {
        double m = 0.1;
        for (int i = 0; i < sheets.size(); i++)
            for (var c : corners(net.minecraft.world.phys.Vec3.ZERO, 0, sheets, i, 0.01f)) m = Math.max(m, Math.hypot(c.x, c.z));
        return (float) Math.min(1.5, m * 2);
    }
}
