package br.com.closelook.client.world;

import br.com.closelook.CloseLook;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * Tudo que o mod desenha no mundo (objetos na mesa, papéis, estantes) vai para a placa de vídeo junto, uma vez por
 * textura e por quadro. Sem isto cada copo ou folha troca de textura várias vezes, e uma sala cheia pesa.
 * Só vale durante o desenho do mundo; em telas e na mão, usa os buffers de sempre.
 */
@Mod.EventBusSubscriber(modid = CloseLook.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class WorldBatch {
    /** Ordem de envio: o que é transparente precisa vir depois do que está atrás dele. */
    public static final int OPAQUE = 0, INSIDE = 1, GLASS = 2, OVER = 3, TEXT = 4;
    static final int LAYERS = 5;
    @SuppressWarnings("unchecked")
    private static final Map<RenderType, BufferBuilder>[] OPEN = new Map[LAYERS];
    private static final ArrayDeque<BufferBuilder> FREE = new ArrayDeque<>();
    private static final MultiBufferSource[] VIEW = new MultiBufferSource[LAYERS];
    private static boolean active;
    /** Destino no lugar do lote, enquanto uma região de objetos parados é montada ({@link StaticMeshes}). */
    private static MultiBufferSource[] target;

    static {
        for (int i = 0; i < LAYERS; i++) {
            Map<RenderType, BufferBuilder> open = OPEN[i] = new LinkedHashMap<>();
            VIEW[i] = type -> open.computeIfAbsent(type, WorldBatch::begin);
        }
    }

    private WorldBatch() {
    }

    private static BufferBuilder begin(RenderType type) {
        BufferBuilder b = FREE.poll();
        if (b == null) b = new BufferBuilder(4096);
        b.begin(type.mode(), type.format());
        return b;
    }

    /** Os buffers do lote, na camada pedida; fora do desenho do mundo, os próprios {@code buffers}. */
    public static MultiBufferSource layer(int layer, MultiBufferSource buffers) {
        return target != null ? target[layer] : active ? VIEW[layer] : buffers;
    }

    static MultiBufferSource[] target(MultiBufferSource[] t) {
        MultiBufferSource[] old = target;
        target = t;
        return old;
    }

    public static VertexConsumer buffer(int layer, MultiBufferSource buffers, RenderType type) {
        return layer(layer, buffers).getBuffer(type);
    }

    public static void start() {
        active = true;
    }

    public static void flush(RenderLevelStageEvent e) {
        active = false;
        var cam = e.getCamera().getPosition();
        try {
            StaticMeshes.prepare(cam);
        } catch (RuntimeException x) {
            StaticMeshes.fail(x);
        }
        for (int i = 0; i < LAYERS; i++) {
            try {
                StaticMeshes.layer(i, e, cam);
            } catch (RuntimeException x) {
                StaticMeshes.fail(x);
            }
            Map<RenderType, BufferBuilder> open = OPEN[i];
            if (open.isEmpty()) continue;
            open.forEach((type, b) -> {
                type.end(b, RenderSystem.getVertexSorting());
                FREE.add(b);
            });
            open.clear();
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            start();
            StaticMeshes.begin();
        }
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) flush(e);
    }

    // ------------------------------------------------------------------ o que se lê do item

    private record Read(CompoundTag tag, Map<String, Object> values) {
    }

    private static final Map<ItemStack, Read> READ = new WeakHashMap<>();

    /**
     * Guarda o que foi lido dos dados de um objeto do mundo (a comida do prato, as canetas do porta-lápis) em vez de
     * ler tudo a cada quadro. O objeto que muda chega do servidor como outro item, e é lido de novo.
     */
    @SuppressWarnings("unchecked")
    public static <T> T read(ItemStack s, String what, Function<ItemStack, T> reader) {
        if (!active && target == null) return reader.apply(s);
        Read r = READ.get(s);
        if (r == null || r.tag != s.getTag()) READ.put(s, r = new Read(s.getTag(), new HashMap<>()));
        return (T) r.values.computeIfAbsent(what, k -> reader.apply(s));
    }
}
