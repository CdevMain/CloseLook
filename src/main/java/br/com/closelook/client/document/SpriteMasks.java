package br.com.closelook.client.document;

import br.com.closelook.CloseLook;
import br.com.closelook.document.DocumentSprite;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Máscara de pixels opacos de cada sprite: o sprite só "existe" onde a textura tem pixel visível
 * (queimadura, digital, mancha). Usada para selecionar pelo pixel exato; nas áreas transparentes o que
 * está por baixo (texto, por exemplo) continua visível e clicável.
 */
public final class SpriteMasks {
    /** Alfa mínimo para o pixel contar como parte do sprite. */
    public static final int ALPHA_THRESHOLD = 24;
    private static final Map<DocumentSprite, Mask> CACHE = new EnumMap<>(DocumentSprite.class);

    private record Mask(int width, int height, boolean[] solid) {
        boolean at(int x, int y) {
            return x >= 0 && y >= 0 && x < width && y < height && solid[y * width + x];
        }
    }

    private SpriteMasks() {
    }

    /** Pixel (em coordenadas do sprite, sem escala) é opaco? */
    public static boolean solid(DocumentSprite sprite, double sx, double sy) {
        Mask m = CACHE.computeIfAbsent(sprite, SpriteMasks::load);
        if (m == null) return sx >= 0 && sy >= 0 && sx < sprite.width() && sy < sprite.height();
        // A textura pode ter resolução diferente do tamanho lógico do sprite.
        int x = (int) Math.floor(sx * m.width() / sprite.width());
        int y = (int) Math.floor(sy * m.height() / sprite.height());
        return m.at(x, y);
    }

    private static Mask load(DocumentSprite sprite) {
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(DocumentRenderer.sprite(sprite));
        if (res.isEmpty()) return null;
        try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
            int w = img.getWidth(), h = img.getHeight();
            boolean[] solid = new boolean[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    solid[y * w + x] = ((img.getPixelRGBA(x, y) >>> 24) & 0xFF) >= ALPHA_THRESHOLD;
            return new Mask(w, h, solid);
        } catch (Exception e) {
            CloseLook.LOGGER.warn("Close Look: máscara do sprite {} indisponível", sprite, e);
            return null;
        }
    }

    /** Recarregar pacotes de recursos pode trocar as texturas. */
    public static void clear() {
        CACHE.clear();
    }
}
