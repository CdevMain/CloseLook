package br.com.closelook.world;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Disposição dos papéis presos numa mesma parede: o primeiro fica no centro e os seguintes "ao lado, um pouco
 * acima", com leve inclinação. A mesma matriz é usada para desenhar, para o contorno e para saber qual papel o
 * jogador está olhando, então o contorno coincide exatamente com o papel (não com a hitbox).
 */
public final class WallLayout {
    public static final int MAX = 4;
    /** Folga mínima entre os contornos de dois papéis (em blocos). */
    public static final float GAP = 0.03f;
    /** Rotação extra e quanto acima fica cada papel (o 1º no centro, o 2º à direita, o 3º à esquerda, o 4º mais à direita). */
    private static final float[] ROT = {0, 3, -3, 2}, RISE = {0, 0.06f, 0.09f, 0.03f};
    /** Distância da parede até o plano dos papéis (cada papel um pouco mais à frente que o anterior). */
    public static final float BASE_Z = 0.025f, STEP_Z = 0.003f;

    private WallLayout() {
    }

    /** Meia largura e meia altura do retângulo que envolve o papel já girado (o contorno de seleção inteiro). */
    public static float[] extent(CompoundTag sheet, float rotDeg) {
        float[] hs = halfSize(sheet);
        double r = Math.toRadians(Math.abs(rotDeg));
        return new float[]{(float) (hs[0] * Math.cos(r) + hs[1] * Math.sin(r)), (float) (hs[0] * Math.sin(r) + hs[1] * Math.cos(r))};
    }

    /**
     * Posição de cada papel: lado a lado, cada um um pouco acima, afastados pelo tamanho real do contorno (com a
     * inclinação). Nenhum contorno encosta em outro.
     */
    public static float[][] layout(List<CompoundTag> sheets) {
        int n = Math.min(sheets.size(), MAX);
        float[][] out = new float[n][];
        float[] ex = new float[n];
        for (int i = 0; i < n; i++) ex[i] = extent(sheets.get(i), ROT[i] + tilt(sheets.get(i)))[0];
        for (int i = 0; i < n; i++) {
            float x = switch (i) {
                case 0 -> 0;
                case 1 -> ex[0] + GAP + ex[1];
                case 2 -> -(ex[0] + GAP + ex[2]);
                default -> out[1][0] + ex[1] + GAP + ex[3];
            };
            out[i] = new float[]{x, RISE[i], ROT[i]};
        }
        return out;
    }

    /** Meio vão horizontal e vertical ocupado pelos papéis em volta do ponto (para a hitbox da entidade). */
    public static float[] span(List<CompoundTag> sheets) {
        float[][] l = layout(sheets);
        float hx = 0.2f, hy = 0.2f;
        for (int i = 0; i < l.length; i++) {
            float[] e = extent(sheets.get(i), l[i][2] + tilt(sheets.get(i)));
            hx = Math.max(hx, Math.abs(l[i][0]) + e[0]);
            hy = Math.max(hy, Math.abs(l[i][1]) + e[1]);
        }
        return new float[]{hx, hy};
    }

    public static float tilt(CompoundTag sheet) {
        return ((sheet.getInt("seed") & 0xFF) / 255f - 0.5f) * 6f;
    }

    /** Matriz local do papel {@code index}, a partir da posição da entidade (o mesmo que o renderizador aplica). */
    public static Matrix4f local(float entityYRot, List<CompoundTag> sheets, int index) {
        CompoundTag sheet = sheets.get(index);
        float[] o = layout(sheets)[index];
        return new Matrix4f()
                .rotateY((float) Math.toRadians(180f - entityYRot))
                // z local positivo aponta para a parede: cada papel novo fica um pouco mais à frente.
                .translate(0, 0, BASE_Z - STEP_Z * index)
                // O papel olha para -Z: a direita de quem olha é -X.
                .translate(-o[0], o[1], 0)
                .rotateZ((float) Math.toRadians(o[2] + tilt(sheet)));
    }

    /** Cantos do papel no mundo (sentido horário). */
    public static Vec3[] corners(Vec3 origin, float entityYRot, List<CompoundTag> sheets, int index, float halfW, float halfH) {
        Matrix4f m = local(entityYRot, sheets, index);
        float[][] c = {{-halfW, -halfH}, {-halfW, halfH}, {halfW, halfH}, {halfW, -halfH}};
        Vec3[] out = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            Vector4f v = m.transform(new Vector4f(c[i][0], c[i][1], 0, 1));
            out[i] = origin.add(v.x, v.y, v.z);
        }
        return out;
    }

    /** Distância do raio até o papel, ou NaN se o raio não passa por dentro dele. */
    public static double rayHit(Vec3 from, Vec3 dir, Vec3[] c) {
        Vec3 e1 = c[1].subtract(c[0]), e2 = c[3].subtract(c[0]);
        Vec3 n = e1.cross(e2);
        double denom = n.dot(dir);
        if (Math.abs(denom) < 1e-9) return Double.NaN;
        double t = n.dot(c[0].subtract(from)) / denom;
        if (t < 0) return Double.NaN;
        Vec3 p = from.add(dir.scale(t)).subtract(c[0]);
        double a = p.dot(e1) / e1.lengthSqr(), b = p.dot(e2) / e2.lengthSqr();
        return a >= 0 && a <= 1 && b >= 0 && b <= 1 ? t : Double.NaN;
    }

    /** Índice do papel olhado (o da frente ganha), ou -1. {@code sizes[i]} = meia largura e meia altura. */
    public static int pick(Vec3 eye, Vec3 dir, Vec3 origin, float yRot, List<CompoundTag> sheets, List<float[]> halfSizes,
                           double maxDist) {
        int best = -1;
        double bestT = maxDist;
        for (int i = sheets.size() - 1; i >= 0; i--) {
            float[] hs = halfSizes.get(i);
            double t = rayHit(eye, dir, corners(origin, yRot, sheets, i, hs[0], hs[1]));
            // Os papéis de cima ficam milímetros à frente: em caso de quase empate, ganha o de índice maior.
            if (!Double.isNaN(t) && t < bestT - 1e-4) {
                bestT = t;
                best = i;
            }
        }
        return best;
    }

    /** Largura e altura do papel em blocos (grupos de notas ocupam a área das notas juntas). */
    public static float[] size(String type, int notes) {
        return switch (type) {
            case "SMALL_NOTE" -> notes >= 3 ? new float[]{0.62f, 0.62f} : notes == 2 ? new float[]{0.62f, 0.34f} : new float[]{0.34f, 0.34f};
            case "TORN_PAGE" -> new float[]{0.44f, 0.56f};
            case "PHOTO" -> new float[]{0.42f, 0.49f};
            case "BOOK" -> new float[]{0.4f, 0.53f};
            case "LETTER" -> new float[]{0.44f, 0.31f};
            case "LETTER_OPEN" -> new float[]{0.44f, 0.44f};
            default -> new float[]{0.48f, 0.64f};
        };
    }

    public static float[] halfSize(CompoundTag sheet) {
        float[] s = size(sheet.getString("type"), sheet.getByte("notes"));
        return new float[]{s[0] / 2, s[1] / 2};
    }

    /** Contornos de todos os papéis no mundo. */
    public static List<Vec3[]> quads(Vec3 origin, float yRot, List<CompoundTag> sheets) {
        List<Vec3[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(sheets.size(), MAX); i++) {
            float[] hs = halfSize(sheets.get(i));
            out.add(corners(origin, yRot, sheets, i, hs[0], hs[1]));
        }
        return out;
    }

    /**
     * Dois contornos na mesma parede se sobrepõem? Projeta no plano da parede (eixo horizontal da face e altura) e
     * testa pelos eixos separadores. Contornos em paredes diferentes (outro plano ou outra direção) nunca colidem.
     */
    public static boolean overlap(Vec3[] a, Vec3[] b, Direction facing) {
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        double planeA = alongX ? a[0].z : a[0].x, planeB = alongX ? b[0].z : b[0].x;
        if (Math.abs(planeA - planeB) > 0.08) return false;
        double[][] pa = new double[4][], pb = new double[4][];
        for (int i = 0; i < 4; i++) {
            pa[i] = new double[]{alongX ? a[i].x : a[i].z, a[i].y};
            pb[i] = new double[]{alongX ? b[i].x : b[i].z, b[i].y};
        }
        return !separated(pa, pb) && !separated(pb, pa);
    }

    private static boolean separated(double[][] a, double[][] b) {
        for (int i = 0; i < 4; i++) {
            double nx = -(a[(i + 1) % 4][1] - a[i][1]), ny = a[(i + 1) % 4][0] - a[i][0];
            double minA = Double.MAX_VALUE, maxA = -Double.MAX_VALUE, minB = Double.MAX_VALUE, maxB = -Double.MAX_VALUE;
            for (double[] p : a) {
                double d = p[0] * nx + p[1] * ny;
                minA = Math.min(minA, d);
                maxA = Math.max(maxA, d);
            }
            for (double[] p : b) {
                double d = p[0] * nx + p[1] * ny;
                minB = Math.min(minB, d);
                maxB = Math.max(maxB, d);
            }
            if (maxA <= minB + 1e-6 || maxB <= minA + 1e-6) return true;
        }
        return false;
    }

    @Nullable
    public static Direction horizontal(Direction d) {
        return d.getAxis().isHorizontal() ? d : null;
    }
}
