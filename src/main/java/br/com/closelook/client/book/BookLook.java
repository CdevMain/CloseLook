package br.com.closelook.client.book;

import br.com.closelook.client.world.WorldBatch;
import br.com.closelook.item.RealBookItem;
import br.com.closelook.world.ShelfBooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Cor da capa de qualquer livro: a do importado, a do fichário ou, nos de outros mods, a cor que mais aparece no ícone. */
final class BookLook {
    private BookLook() {
    }

    static int color(ItemStack s) {
        if (s.getItem() instanceof RealBookItem) return RealBookItem.color(s);
        return WorldBatch.read(s, "cover", BookLook::read);
    }

    /** Um pouco mais claro, para os frisos. */
    static int lighter(int rgb) {
        int out = 0;
        for (int i = 0; i < 24; i += 8) out |= ((rgb >> i & 255) * 2 + (0xFFE9C0 >> i & 255)) / 3 << i;
        return out;
    }

    private static int read(ItemStack s) {
        if (ShelfBooks.isBinder(s)) return new int[]{0x2F4A6B, 0x7A2E2E, 0x2F5B45, 0x3C3A42}[Math.floorMod(s.getHoverName().getString().hashCode(), 4)];
        if (s.is(Items.BOOK)) return 0x7A4A28;
        if (s.is(Items.WRITABLE_BOOK)) return 0x6B4226;
        if (s.is(Items.WRITTEN_BOOK)) return 0x8A3A2C;
        if (s.is(Items.ENCHANTED_BOOK)) return 0x5B2F7E;
        try {
            return fromIcon(Minecraft.getInstance().getItemRenderer().getModel(s, null, null, 0).getParticleIcon());
        } catch (RuntimeException e) {
            return 0x6B4226;
        }
    }

    /** A faixa de cor com mais pixels, sem contar o contorno escuro nem as páginas claras. */
    private static int fromIcon(TextureAtlasSprite icon) {
        int[] n = new int[512], r = new int[512], g = new int[512], b = new int[512];
        int best = -1;
        for (int y = 0; y < icon.contents().height(); y++)
            for (int x = 0; x < icon.contents().width(); x++) {
                int p = icon.getPixelRGBA(0, x, y);
                if (p >>> 24 < 128) continue;
                int pr = p & 255, pg = p >> 8 & 255, pb = p >> 16 & 255, max = Math.max(pr, Math.max(pg, pb)), min = Math.min(pr, Math.min(pg, pb));
                if (max < 45 || min > 165) continue;
                int k = pr >> 5 << 6 | pg >> 5 << 3 | pb >> 5;
                n[k] += 2 + (max - min) / 40;
                r[k] = pr;
                g[k] = pg;
                b[k] = pb;
                if (best < 0 || n[k] > n[best]) best = k;
            }
        return best < 0 ? 0x6B4226 : r[best] << 16 | g[best] << 8 | b[best];
    }
}
