package br.com.closelook.world;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import net.minecraft.world.phys.Vec3;

/**
 * Geometria das molduras de fotos, compartilhada pelo servidor (qual foto o jogador está olhando) e pelo desenho.
 * Espaço local: a foto olha para -Z; a direita de quem olha é -X (mesma convenção de {@link WallLayout}).
 */
public final class FrameLayout {
    /** Moldura de parede: grade 2x2. */
    public static final int WALL_SLOTS = 4;
    public static final float WALL_SCALE = 0.9f;
    public static final float WALL_CELL_W = 0.44f, WALL_CELL_H = 0.5f;
    public static final float WALL_BORDER = 0.06f, WALL_DEPTH = 0.06f;
    /** Porta-retrato de mesa: uma foto, em pé e inclinado para trás. */
    public static final float DESK_SCALE = 0.6f;
    public static final float DESK_BORDER = 0.035f, DESK_DEPTH = 0.03f, DESK_TILT = 14f;

    private FrameLayout() {
    }

    public static float wallOuterW() {
        return WALL_CELL_W * 2 + WALL_BORDER * 2;
    }

    public static float wallOuterH() {
        return WALL_CELL_H * 2 + WALL_BORDER * 2;
    }

    public static float deskPhotoW() {
        return 0.42f * DESK_SCALE;
    }

    public static float deskPhotoH() {
        return 0.49f * DESK_SCALE;
    }

    public static float deskOuterW() {
        return deskPhotoW() + DESK_BORDER * 2;
    }

    public static float deskOuterH() {
        return deskPhotoH() + DESK_BORDER * 2;
    }

    /** Centro da célula na grade de parede (0 = em cima à esquerda de quem olha). */
    public static float[] wallCell(int slot) {
        int col = slot % 2, row = slot / 2;
        return new float[]{col == 0 ? WALL_CELL_W / 2 : -WALL_CELL_W / 2, row == 0 ? WALL_CELL_H / 2 : -WALL_CELL_H / 2};
    }

    /** Matriz do espaço local da moldura (origem: centro da face na parede ou base do porta-retrato na mesa). */
    public static Matrix4f frame(float yRot, boolean wall) {
        Matrix4f m = new Matrix4f().rotateY((float) Math.toRadians(180f - yRot));
        if (!wall) m.rotateX((float) Math.toRadians(DESK_TILT)).translate(0, deskOuterH() / 2 + 0.01f, 0);
        return m;
    }

    /** Ponto da moldura atingido pelo olhar, em coordenadas locais (x, y), ou null se não atinge. */
    public static float[] look(Vec3 origin, float yRot, boolean wall, Vec3 eye, Vec3 dir) {
        Matrix4f inv = frame(yRot, wall).invert();
        Vector4f e = inv.transform(new Vector4f((float) (eye.x - origin.x), (float) (eye.y - origin.y), (float) (eye.z - origin.z), 1));
        Vector4f d = inv.transform(new Vector4f((float) dir.x, (float) dir.y, (float) dir.z, 0));
        float planeZ = wall ? -WALL_DEPTH / 2 : -DESK_DEPTH / 2;
        if (Math.abs(d.z) < 1e-6) return null;
        float t = (planeZ - e.z) / d.z;
        if (t < 0) return null;
        return new float[]{e.x + d.x * t, e.y + d.y * t};
    }

    /** Célula da grade de parede sob o ponto local, ou -1 fora da moldura. */
    public static int wallSlotAt(float x, float y) {
        if (Math.abs(x) > WALL_CELL_W || Math.abs(y) > WALL_CELL_H) return -1;
        return (y >= 0 ? 0 : 2) + (x >= 0 ? 0 : 1);
    }
}
