package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import br.com.closelook.client.document.ClientImages;
import br.com.closelook.config.CloseLookConfig;
import br.com.closelook.network.DocContext;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Objetos parados ficam prontos na memória da placa de vídeo, juntos por região de 16 blocos, em vez de serem montados de
 * novo a cada quadro. A região só é refeita quando algo nela muda (item, lugar, luz, imagem que chegou). Quem acabou de
 * mudar é desenhado do jeito comum por um instante, para um objeto em movimento não refazer a região a cada quadro.
 *
 * <p>Com o Oculus (ou Iris) as regiões valem também na passagem da sombra, que desenha o mundo outra vez: a região é
 * desenhada quando o primeiro objeto dela aparece. Com os shaders do OptiFine, que não dizem quando estão na sombra, tudo
 * volta ao jeito comum.
 */
public final class StaticMeshes {
    /** Desenha o objeto com a origem na posição dele, como no renderizador. */
    @FunctionalInterface
    public interface Painter {
        void draw(PoseStack pose, MultiBufferSource buffers, int light);
    }

    /** Tempo sem mudar para um objeto entrar na região pronta, e quantas regiões se refaz por quadro. */
    private static final long CALM_MS = 250;
    private static final int PER_FRAME = 3;
    /** Transparências perto da câmera são reordenadas quando ela anda mais que isto. */
    private static final double RESORT = 1, RESORT_RANGE = 24;

    private static final class Part {
        Object a, b;
        int extra, light;
        double x, y, z;
        long changed, seen;
        Cell cell;
        Painter painter;
    }

    private record Image(String hash, DocContext ctx, ResourceLocation texture) {
    }

    private static final class Mesh {
        final VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder.SortState sort;
        Vec3 sortedFrom;
        int bytes;
    }

    private static final class Cell {
        final int x, y, z;
        final Map<Object, Part> parts = new LinkedHashMap<>();
        @SuppressWarnings("unchecked")
        final Map<RenderType, Mesh>[] meshes = new Map[WorldBatch.LAYERS];
        final List<Image> images = new ArrayList<>();
        boolean dirty;
        int frame = -1, shadow = -1;
        long used;

        Cell(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            for (int i = 0; i < meshes.length; i++) meshes[i] = new LinkedHashMap<>();
        }

        void free() {
            for (var m : meshes) {
                m.values().forEach(v -> v.vbo.close());
                m.clear();
            }
        }
    }

    private static final Map<Object, Part> PARTS = new java.util.IdentityHashMap<>();
    private static final Map<Long, Cell> CELLS = new HashMap<>();
    private static final ArrayDeque<BufferBuilder> BUILDERS = new ArrayDeque<>();
    private static Level level;
    private static int frame, budget;
    private static long now, swept;
    private static boolean on, broken;
    private static Cell baking;

    private StaticMeshes() {
    }

    // ------------------------------------------------------------------ chamado pelos renderizadores

    /**
     * O objeto já está (ou entra agora) na região pronta? Se não, quem chama desenha do jeito comum.
     *
     * @param a o que define a aparência, comparado por identidade (o item, a lista de papéis), com {@code b} e {@code extra}
     */
    private static boolean submit(PoseStack pose, Object owner, double x, double y, double z, int light, Object a, Object b, int extra, Painter painter) {
        if (shadowPass()) return shadow(pose, owner, a, b, extra);
        if (!on) return false;
        Part p = PARTS.get(owner);
        if (p == null) PARTS.put(owner, p = new Part());
        p.seen = now;
        if (p.a != a || p.b != b || p.extra != extra || p.light != light || p.x != x || p.y != y || p.z != z) {
            leave(owner, p);
            // objeto novo entra logo; o que está mudando espera sossegar
            p.changed = p.a == null ? now - CALM_MS : now;
            p.a = a;
            p.b = b;
            p.extra = extra;
            p.light = light;
            p.x = x;
            p.y = y;
            p.z = z;
        }
        if (p.cell == null) {
            if (now - p.changed < CALM_MS) return false;
            int cx = net.minecraft.util.Mth.floor(x) >> 4, cy = net.minecraft.util.Mth.floor(y) >> 4, cz = net.minecraft.util.Mth.floor(z) >> 4;
            Cell c = CELLS.get(net.minecraft.core.SectionPos.asLong(cx, cy, cz));
            if ((c == null || !c.dirty) && budget <= 0) return false;
            if (c == null) CELLS.put(net.minecraft.core.SectionPos.asLong(cx, cy, cz), c = new Cell(cx << 4, cy << 4, cz << 4));
            spoil(c);
            p.cell = c;
            p.painter = painter;
            c.parts.put(owner, p);
        }
        p.cell.frame = frame;
        return true;
    }

    /**
     * O objeto está se mexendo agora (tampa abrindo, livro saindo): sai da região pronta, senão o desenho parado dele
     * continuaria lá, junto com o que se mexe. Chame em todo quadro em que ele é desenhado do jeito comum sem passar por
     * {@link #submit}.
     */
    public static void moving(Object owner) {
        Part p = PARTS.get(owner);
        if (p == null) return;
        p.changed = now;
        leave(owner, p);
    }

    /** Está numa região pronta? (para os testes e as fotos) */
    public static boolean resting(Object owner) {
        Part p = PARTS.get(owner);
        return p != null && p.cell != null;
    }

    /** Para entidades. */
    static boolean submit(PoseStack pose, Entity e, int light, Object a, Object b, int extra, Painter painter) {
        return submit(pose, e, e.getX(), e.getY(), e.getZ(), light, a, b, extra * 31 + Float.floatToIntBits(e.getYRot()), painter);
    }

    public static boolean submit(PoseStack pose, BlockEntity be, int light, Object a, Object b, int extra, Painter painter) {
        return submit(pose, be, be.getBlockPos().getX(), be.getBlockPos().getY(), be.getBlockPos().getZ(), light, a, b, extra, painter);
    }

    /**
     * Na sombra, a região inteira é desenhada com a posição do primeiro objeto dela; os outros já estão prontos. O que
     * ainda não entrou numa região, ou mudou, é desenhado do jeito comum.
     */
    private static boolean shadow(PoseStack pose, Object owner, Object a, Object b, int extra) {
        Part p = PARTS.get(owner);
        if (p == null || p.cell == null || p.cell.dirty || p.a != a || p.b != b || p.extra != extra) return false;
        Cell c = p.cell;
        c.used = now;
        if (c.shadow == frame) return true;
        c.shadow = frame;
        pose.pushPose();
        pose.translate(c.x - p.x, c.y - p.y, c.z - p.z);
        try {
            for (int i = WorldBatch.OPAQUE; i <= WorldBatch.GLASS; i++) c.meshes[i].forEach((type, m) -> {
                type.setupRenderState();
                m.vbo.bind();
                m.vbo.drawWithShader(pose.last().pose(), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
                VertexBuffer.unbind();
                type.clearRenderState();
            });
        } catch (RuntimeException x) {
            fail(x);
        }
        pose.popPose();
        return true;
    }

    /** Refazendo uma região agora: tudo com detalhe, e as leituras dos itens ficam guardadas. */
    public static boolean baking() {
        return baking != null;
    }

    /** Uma imagem apareceu na região: quando a textura dela mudar (chegou, foi descartada), refaz. */
    public static void image(String hash, DocContext ctx, ClientImages.Entry e) {
        if (baking != null) baking.images.add(new Image(hash, ctx, e.texture));
    }

    private static void spoil(Cell c) {
        if (!c.dirty) budget--;
        c.dirty = true;
    }

    private static void leave(Object owner, Part p) {
        if (p.cell == null) return;
        p.cell.parts.remove(owner);
        spoil(p.cell);
        p.cell = null;
        p.painter = null;
    }

    private static boolean gone(Object owner) {
        return owner instanceof Entity e ? e.isRemoved() : owner instanceof BlockEntity be && be.isRemoved();
    }

    // ------------------------------------------------------------------ o quadro

    static void begin() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            level = mc.level;
        }
        boolean shaded = foreignShaders();
        // o formato dos vértices muda com os shaders: ao ligar ou desligar, refaz tudo
        if (shaded != wasShaded) clear();
        wasShaded = shaded;
        on = !broken && level != null && CloseLookConfig.staticMeshes() && (!shaded || shadowPass != null);
        if (!on && !CELLS.isEmpty()) clear();
        frame++;
        budget = PER_FRAME;
        now = net.minecraft.Util.getMillis();
    }

    private static final List<Cell> SHOWN = new ArrayList<>();
    private static int sorts;

    /** Monta o que mudou nas regiões à vista. */
    static void prepare(Vec3 cam) {
        SHOWN.clear();
        if (!on) return;
        on = false;
        sorts = 4;
        for (Iterator<Cell> it = CELLS.values().iterator(); it.hasNext(); ) {
            Cell c = it.next();
            c.parts.entrySet().removeIf(x -> {
                if (!gone(x.getKey())) return false;
                PARTS.remove(x.getKey());
                c.dirty = true;
                return true;
            });
            if (c.frame != frame) {
                if (c.parts.isEmpty() || now - c.used > 60_000) {
                    // longe há um minuto: devolve a memória (os objetos entram de novo quando aparecerem)
                    c.parts.keySet().forEach(PARTS::remove);
                    c.free();
                    it.remove();
                }
                continue;
            }
            c.used = now;
            for (Image i : c.images)
                if (ClientImages.get(i.hash, i.ctx).texture != i.texture) c.dirty = true;
            if (c.dirty) bake(c, cam);
            SHOWN.add(c);
        }
        if (now - swept > 10_000) {
            swept = now;
            PARTS.entrySet().removeIf(x -> x.getValue().cell == null && now - x.getValue().seen > 10_000);
        }
    }

    /** Desenha uma camada das regiões à vista; a mesma camada dos objetos que se mexem vem logo depois. */
    static void layer(int layer, RenderLevelStageEvent e, Vec3 cam) {
        if (SHOWN.isEmpty()) return;
        Map<RenderType, List<Cell>> by = new LinkedHashMap<>();
        for (Cell c : SHOWN) for (RenderType t : c.meshes[layer].keySet()) by.computeIfAbsent(t, k -> new ArrayList<>()).add(c);
        if (by.isEmpty()) return;
        PoseStack pose = e.getPoseStack();
        // as regiões estão em coordenadas do mundo, não da câmera: a luz e a névoa também
        Matrix3f view = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        RenderSystem.setInverseViewRotationMatrix(new Matrix3f());
        light(new Matrix4f());
        by.forEach((type, cells) -> {
            type.setupRenderState();
            for (Cell c : cells) {
                Mesh m = c.meshes[layer].get(type);
                m.vbo.bind();
                if (m.sort != null && sorts > 0 && cam.distanceToSqr(m.sortedFrom) > RESORT * RESORT
                        && cam.distanceToSqr(c.x + 8, c.y + 8, c.z + 8) < RESORT_RANGE * RESORT_RANGE) {
                    sorts--;
                    resort(c, m, type, cam);
                }
                pose.pushPose();
                pose.translate(c.x - cam.x, c.y - cam.y, c.z - cam.z);
                m.vbo.drawWithShader(pose.last().pose(), e.getProjectionMatrix(), RenderSystem.getShader());
                pose.popPose();
            }
            VertexBuffer.unbind();
            type.clearRenderState();
        });
        RenderSystem.setInverseViewRotationMatrix(view);
        light(pose.last().pose());
    }

    private static void light(Matrix4f m) {
        if (level != null && Minecraft.getInstance().level.effects().constantAmbientLight()) Lighting.setupNetherLevel(m);
        else Lighting.setupLevel(m);
    }

    private static VertexSorting from(Cell c, Vec3 cam) {
        return VertexSorting.byDistance((float) (cam.x - c.x), (float) (cam.y - c.y), (float) (cam.z - c.z));
    }

    /** Só a ordem das faces transparentes; as faces continuam na placa. */
    private static void resort(Cell c, Mesh m, RenderType type, Vec3 cam) {
        // o Minecraft espera um buffer onde coubessem também os vértices, mesmo mandando só a ordem
        if (sorter == null || sorterBytes < m.bytes) sorter = new BufferBuilder((sorterBytes = Math.max(1 << 16, m.bytes * 2)) / 6 + 1);
        BufferBuilder b = sorter;
        b.begin(type.mode(), type.format());
        b.restoreSortState(m.sort);
        b.setQuadSorting(from(c, cam));
        m.sort = b.getSortState();
        m.vbo.upload(b.end());
        m.sortedFrom = cam;
    }

    private static BufferBuilder sorter;
    private static int sorterBytes;

    private static BufferBuilder builder() {
        BufferBuilder b = BUILDERS.poll();
        return b == null ? new BufferBuilder(16384) : b;
    }

    private static void bake(Cell c, Vec3 cam) {
        c.dirty = false;
        c.images.clear();
        @SuppressWarnings("unchecked")
        Map<RenderType, BufferBuilder>[] open = new Map[WorldBatch.LAYERS];
        MultiBufferSource[] view = new MultiBufferSource[WorldBatch.LAYERS];
        for (int i = 0; i < open.length; i++) {
            Map<RenderType, BufferBuilder> o = open[i] = new LinkedHashMap<>();
            view[i] = type -> o.computeIfAbsent(type, t -> {
                BufferBuilder b = builder();
                b.begin(t.mode(), t.format());
                return b;
            });
        }
        baking = c;
        MultiBufferSource[] before = WorldBatch.target(view);
        try {
            PoseStack pose = new PoseStack();
            for (Part p : c.parts.values()) {
                pose.pushPose();
                pose.translate(p.x - c.x, p.y - c.y, p.z - c.z);
                p.painter.draw(pose, view[WorldBatch.OPAQUE], p.light);
                pose.popPose();
            }
        } finally {
            WorldBatch.target(before);
            baking = null;
        }
        for (int i = 0; i < open.length; i++) {
            Map<RenderType, Mesh> old = c.meshes[i], fresh = new LinkedHashMap<>();
            boolean sorted = i == WorldBatch.INSIDE || i == WorldBatch.GLASS || i == WorldBatch.OVER;
            open[i].forEach((type, b) -> {
                BufferBuilder.SortState sort = null;
                if (sorted) {
                    b.setQuadSorting(from(c, cam));
                    sort = b.getSortState();
                }
                BufferBuilder.RenderedBuffer done = b.endOrDiscardIfEmpty();
                BUILDERS.add(b);
                if (done == null) return;
                Mesh m = old.remove(type);
                if (m == null) m = new Mesh();
                m.sort = sort;
                m.bytes = done.drawState().vertexBufferSize();
                m.sortedFrom = cam;
                m.vbo.bind();
                m.vbo.upload(done);
                fresh.put(type, m);
            });
            old.values().forEach(m -> m.vbo.close());
            old.clear();
            old.putAll(fresh);
        }
        VertexBuffer.unbind();
    }

    /** Algo deu errado (outro mod de vídeo, por exemplo): desliga até reiniciar e volta ao jeito comum, sem derrubar o jogo. */
    static void fail(RuntimeException e) {
        CloseLook.LOGGER.error("Close Look: objetos parados voltam ao desenho comum", e);
        broken = true;
        on = false;
        clear();
    }

    /** Ao trocar de mundo ou recarregar os recursos. */
    public static void clear() {
        CELLS.values().forEach(Cell::free);
        CELLS.clear();
        PARTS.clear();
        SHOWN.clear();
    }

    // ------------------------------------------------------------------ shaders de terceiros

    private static Method shaders, shadowPass;
    private static boolean wasShaded;
    private static Object shadersApi;
    private static boolean looked;

    private static boolean shadowPass() {
        if (!wasShaded || shadowPass == null) return false;
        try {
            return Boolean.TRUE.equals(shadowPass.invoke(shadersApi));
        } catch (ReflectiveOperationException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível saber se é a passagem da sombra", e);
            shadowPass = null;
            return false;
        }
    }

    private static boolean foreignShaders() {
        if (!looked) {
            looked = true;
            try {
                if (ModList.get().isLoaded("oculus") || ModList.get().isLoaded("iris")) {
                    Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                    shadersApi = api.getMethod("getInstance").invoke(null);
                    shaders = api.getMethod("isShaderPackInUse");
                    shadowPass = api.getMethod("isRenderingShadowPass");
                } else shaders = Class.forName("net.optifine.Config").getMethod("isShaders");
            } catch (ReflectiveOperationException | LinkageError e) {
                shaders = null;
            }
        }
        if (shaders == null) return false;
        try {
            return Boolean.TRUE.equals(shaders.invoke(shadersApi));
        } catch (ReflectiveOperationException e) {
            CloseLook.LOGGER.warn("Close Look: não foi possível saber se há shaders ligados", e);
            shaders = null;
            return false;
        }
    }
}
