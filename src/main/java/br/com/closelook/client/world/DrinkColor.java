package br.com.closelook.client.world;

import br.com.closelook.world.Drink;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Cor do líquido tirada do próprio item da bebida: se o item é tingido (poções), a cor do tingimento; senão a cor
 * dominante do sprite (as cores mais saturadas pesam mais, o vidro e o contorno quase não contam).
 */
public final class DrinkColor {
    private static final Map<String, Integer> CACHE = new HashMap<>();

    private DrinkColor() {
    }

    /** Cor do que está dentro do copo; -1 se vazio. */
    public static int liquid(ItemStack cup) {
        if (Drink.isCoffee(cup)) return Drink.COFFEE_COLOR;
        ItemStack d = Drink.contents(cup);
        return d.isEmpty() ? -1 : of(d);
    }

    /** Cor do resto da última bebida; -1 se limpo. */
    public static int residue(ItemStack cup) {
        Drink.Residue r = Drink.residue(cup);
        if (r == null) return -1;
        return r.coffee() ? Drink.COFFEE_COLOR : r.drink().isEmpty() ? 0x7A6A50 : of(r.drink());
    }

    public static int of(ItemStack drink) {
        if (drink.getItem() instanceof br.com.closelook.item.LiquorItem l) return l.liquor.color;
        // os feitos antes de cada antídoto ter a sua cor também mudam
        if (br.com.closelook.lab.Chemistry.kind(drink) == br.com.closelook.lab.Chemistry.Kind.ANTIDOTE)
            return br.com.closelook.lab.Chemistry.antidoteColor(br.com.closelook.lab.Chemistry.cures(drink));
        String key = drink.getItem() + "|" + (drink.getTag() == null ? "" : drink.getTag().hashCode());
        Integer cached = CACHE.get(key);
        if (cached != null) return cached;
        int c;
        try {
            int tint = Minecraft.getInstance().getItemColors().getColor(drink, 0);
            c = tint != -1 && (tint & 0xFFFFFF) != 0xFFFFFF ? tint & 0xFFFFFF : spriteColor(drink);
        } catch (RuntimeException e) {
            c = 0x6A8AB0;
        }
        if (CACHE.size() > 512) CACHE.clear();
        CACHE.put(key, c);
        return c;
    }

    private static int spriteColor(ItemStack drink) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getItemRenderer().getModel(drink, null, null, 0).getParticleIcon();
        ResourceLocation name = sprite.contents().name();
        ResourceLocation file = new ResourceLocation(name.getNamespace(), "textures/" + name.getPath() + ".png");
        var res = Minecraft.getInstance().getResourceManager().getResource(file);
        if (res.isEmpty()) return 0x6A8AB0;
        try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
            return dominant(img);
        } catch (Exception e) {
            return 0x6A8AB0;
        }
    }

    /** Cor dominante: média ponderada pela saturação, por faixas de matiz; a faixa mais forte vence. */
    static int dominant(NativeImage img) {
        double[][] bins = new double[13][4];
        int h = Math.min(img.getHeight(), img.getWidth()); // texturas animadas: só o primeiro quadro
        for (int y = 0; y < h; y++)
            for (int x = 0; x < img.getWidth(); x++) {
                int abgr = img.getPixelRGBA(x, y);
                int a = (abgr >>> 24) & 0xFF;
                if (a < 128) continue;
                int r = abgr & 0xFF, g = (abgr >> 8) & 0xFF, b = (abgr >> 16) & 0xFF;
                float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
                int bin = hsb[1] < 0.18f ? 12 : Math.min(11, (int) (hsb[0] * 12));
                double w = bin == 12 ? 0.25 : 0.3 + hsb[1] * hsb[2];
                bins[bin][0] += r * w;
                bins[bin][1] += g * w;
                bins[bin][2] += b * w;
                bins[bin][3] += w;
            }
        int best = 12;
        for (int i = 0; i < 12; i++) if (bins[i][3] > bins[best][3]) best = i;
        double[] s = bins[best];
        if (s[3] == 0) return 0x6A8AB0;
        return ((int) (s[0] / s[3]) << 16) | ((int) (s[1] / s[3]) << 8) | (int) (s[2] / s[3]);
    }
}
