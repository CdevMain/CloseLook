package br.com.closelook.lab;

import br.com.closelook.core.DocumentManager;
import br.com.closelook.core.InvestigationStorage;
import br.com.closelook.core.LabService;
import br.com.closelook.core.SharingManager;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.document.DocumentType;
import br.com.closelook.document.ImageStore;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Liquids;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Comparação de amostras no microscópio. Cada líquido tem a fileira de cores dele e, por baixo, uma por composto. Numa
 * bebida ou comida crua só metade das cores de cada composto aparece; fervida no bico de gás, aparecem todas. Comparar
 * com algo conhecido mostra o que as duas têm em comum.
 */
public final class Traces {
    /** Uma fileira: as cores ({@code -1} = ainda não se vê) e se é um composto (e não o próprio líquido). */
    public record Trace(int[] code, boolean compound) {
        public boolean whole() {
            for (int c : code) if (c < 0) return false;
            return true;
        }
    }

    private Traces() {
    }

    /** As fileiras de uma lâmina, amostra, tubo, garrafa ou comida; vazia se não há o que ver. */
    public static List<Trace> of(ItemStack s) {
        SampleItem.Data d = s.getItem() instanceof SlideItem ? SlideItem.sample(s) : s.getItem() instanceof SampleItem ? SampleItem.read(s) : null;
        List<SampleItem.Liquid> liquids = new ArrayList<>();
        if (d != null) liquids.addAll(d.liquids());
        else if (!(s.getItem() instanceof SlideItem) && !(s.getItem() instanceof SampleItem)) {
            SampleItem.Data now = LabService.sampleOf(s, net.minecraft.util.RandomSource.create(0));
            if (now != null) liquids.addAll(now.liquids());
        }
        List<Trace> out = new ArrayList<>();
        for (SampleItem.Liquid l : liquids) for (Trace t : of(l.key())) add(out, t);
        return out;
    }

    public static List<Trace> of(String key) {
        List<Trace> out = new ArrayList<>();
        boolean boiled = key.startsWith("closelook:");
        List<int[]> inside = Chemistry.compounds(key);
        // o extrato de um composto só já é o próprio composto
        if (!boiled || inside.size() != 1) add(out, new Trace(Liquids.colorCode(key), false));
        for (int[] c : inside) {
            int[] seen = c.clone();
            if (!boiled) for (int i = 1; i < seen.length; i += 2) seen[i] = -1;
            add(out, new Trace(seen, true));
        }
        return out;
    }

    private static void add(List<Trace> out, Trace t) {
        for (int i = 0; i < out.size(); i++) {
            Trace o = out.get(i);
            if (o.compound != t.compound || !same(o, t)) continue;
            if (t.whole()) out.set(i, t);
            return;
        }
        out.add(t);
    }

    /** Iguais em todas as cores que dá para ver nas duas. */
    public static boolean same(Trace a, Trace b) {
        if (a.compound != b.compound || a.code.length != b.code.length) return false;
        for (int i = 0; i < a.code.length; i++) if (a.code[i] >= 0 && b.code[i] >= 0 && a.code[i] != b.code[i]) return false;
        return true;
    }

    /** Para cada fileira de {@code a}, o número do par (1, 2...) ou 0 se {@code b} não tem igual. */
    public static int[] pairs(List<Trace> a, List<Trace> b) {
        int[] out = new int[a.size()];
        int n = 0;
        for (int i = 0; i < out.length; i++) for (Trace t : b) if (same(a.get(i), t)) {
            out[i] = ++n;
            break;
        }
        return out;
    }

    /** O mesmo número, visto do outro lado. */
    public static int[] pairsOf(List<Trace> b, List<Trace> a, int[] pairs) {
        int[] out = new int[b.size()];
        for (int j = 0; j < out.length; j++) for (int i = 0; i < pairs.length; i++) if (pairs[i] > 0 && same(a.get(i), b.get(j))) {
            out[j] = pairs[i];
            break;
        }
        return out;
    }

    public static Component nameOf(ItemStack s) {
        SampleItem.Data d = s.getItem() instanceof SlideItem ? SlideItem.sample(s) : s.getItem() instanceof SampleItem ? SampleItem.read(s) : null;
        if (d != null) return Component.literal(d.code());
        SampleItem.Liquid l = SlideItem.liquidOf(s);
        return l != null ? Component.literal(l.name()) : s.getHoverName();
    }

    // ------------------------------------------------------------------ anotar

    /** Desenho das duas amostras lado a lado, com uma linha ligando as fileiras iguais. */
    private static byte[] picture(List<Trace> a, List<Trace> b, int[] pa, int[] pb) throws IOException {
        int chip = 7, row = 12, side = 6 * (chip + 1), gap = 26, w = 10 + side * 2 + gap, h = 8 + Math.max(1, Math.max(a.size(), b.size())) * row,
                k = Math.max(1, Math.min(4, ImageStore.MAX_DIMENSION / Math.max(w, h)));
        BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) o.setRGB(x, y, x == 0 || y == 0 || x == w - 1 || y == h - 1 ? 0xB8AC94 : 0xF4EEDF);
        for (int s = 0; s < 2; s++) {
            List<Trace> rows = s == 0 ? a : b;
            for (int r = 0; r < rows.size(); r++)
                for (int i = 0; i < rows.get(r).code.length && i < 6; i++) {
                    int c = rows.get(r).code[i], rgb = c < 0 ? 0xD8CFBC : Liquids.PALETTE[c], x0 = 5 + s * (side + gap) + i * (chip + 1), y0 = 6 + r * row;
                    for (int y = 0; y < chip; y++) for (int x = 0; x < chip; x++) {
                        boolean edge = x == 0 || y == 0 || x == chip - 1 || y == chip - 1;
                        o.setRGB(x0 + x, y0 + y, edge ? c < 0 ? 0xB8AC94 : (rgb >> 1) & 0x7F7F7F : rgb);
                    }
                }
        }
        for (int i = 0; i < pa.length; i++) for (int j = 0; j < pb.length; j++) {
            if (pa[i] == 0 || pa[i] != pb[j]) continue;
            int x0 = 5 + side + 1, x1 = 5 + side + gap - 3, y0 = 6 + i * row + chip / 2, y1 = 6 + j * row + chip / 2, mid = (x0 + x1) / 2;
            for (int x = x0; x <= x1; x++) for (int t = 0; t < 2; t++) o.setRGB(x, (x < mid ? y0 : y1) + t, 0xC23A30);
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1) + 1; y++) for (int t = 0; t < 2; t++) o.setRGB(mid + t, y, 0xC23A30);
        }
        BufferedImage big = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h * k; y++) for (int x = 0; x < w * k; x++) big.setRGB(x, y, o.getRGB(x / k, y / k));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(big, "png", out);
        return out.toByteArray();
    }

    /** Passa a comparação para uma folha manuscrita, que dá para continuar escrevendo e prender no quadro. */
    public static boolean note(ServerPlayer p, ItemStack left, ItemStack right) {
        List<Trace> a = of(left), b = of(right);
        if (a.isEmpty() || b.isEmpty()) return false;
        int[] pa = pairs(a, b), pb = pairsOf(b, a, pa);
        int liquids = 0, compounds = 0;
        for (int i = 0; i < pa.length; i++) if (pa[i] > 0) if (a.get(i).compound) compounds++; else liquids++;
        boolean pt = LabService.portuguese(p);
        String na = nameOf(left).getString(), nb = nameOf(right).getString();
        DocumentStorage docs = DocumentStorage.get(p.server);
        var actor = SharingManager.Actor.of(InvestigationStorage.get(p.server), p);
        var r = DocumentManager.create(docs, DocumentManager.maxDocuments(), actor, DocumentType.HANDWRITTEN_PAGE, na + " x " + nb, null);
        if (!r.ok()) {
            p.displayClientMessage(Component.translatable(r.status().translationKey()), true);
            return false;
        }
        var page = r.document().pages().get(0);
        page.layers.clear();
        page.layers.add(DocumentLayer.text((pt ? "Comparei " + na + " com " + nb : "I compared " + na + " with " + nb), 20, 22, 160, true));
        float y = 56;
        try {
            var info = docs.storeImage(ImageStore.prepare(picture(a, b, pa, pb)), p.getUUID(), System.currentTimeMillis());
            float w = 152, ih = w * info.height() / Math.max(1, info.width());
            if (ih > 110) {
                w *= 110 / ih;
                ih = 110;
            }
            page.layers.add(DocumentLayer.image(info.hash(), 20 + (152 - w) / 2, y, w, ih));
            y += ih + 8;
        } catch (IOException | ImageStore.ImageException e) {
            br.com.closelook.CloseLook.LOGGER.warn("Close Look: desenho da comparação não gerado", e);
        }
        String end = liquids + compounds == 0 ? (pt ? "Não têm nada em comum." : "They have nothing in common.")
                : (pt ? "Em comum: " : "In common: ") + (liquids > 0 ? liquids + (pt ? " líquido(s)" : " liquid(s)") : "")
                + (liquids > 0 && compounds > 0 ? (pt ? " e " : " and ") : "") + (compounds > 0 ? compounds + (pt ? " composto(s)" : " compound(s)") : "") + ".";
        page.layers.add(DocumentLayer.text(end, 20, y, 160, true));
        r.document().commit(p.getUUID(), p.getName().getString(), System.currentTimeMillis(), "edited");
        docs.put(r.document());
        ItemStack s = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(s, r.document());
        if (!p.getInventory().add(s)) p.drop(s, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.1f);
        p.displayClientMessage(Component.translatable("closelook.microscope.note.done"), true);
        return true;
    }
}
