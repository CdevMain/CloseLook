package br.com.closelook.core;

import br.com.closelook.CloseLook;
import br.com.closelook.document.Document;
import br.com.closelook.document.DocumentLayer;
import br.com.closelook.document.DocumentSprite;
import br.com.closelook.document.DocumentStorage;
import br.com.closelook.item.DocumentItem;
import br.com.closelook.item.DrinkwareItem;
import br.com.closelook.item.LabReportItem;
import br.com.closelook.item.LiquidVesselItem;
import br.com.closelook.item.MagnifierItem;
import br.com.closelook.item.SampleCollectorItem;
import br.com.closelook.item.SampleItem;
import br.com.closelook.lore.LoreObject;
import br.com.closelook.lore.LoreStorage;
import br.com.closelook.network.DocContext;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Laboratório: coleta de amostras (copo, frasco, tubo de ensaio, digital em papel de lore), laudo e exportação do
 * visualizador. A análise em si fica no {@link br.com.closelook.block.LabAnalyzerBlockEntity}.
 */
public final class LabService {
    private LabService() {
    }

    /** O que uma amostra deste recipiente teria; nulo se não houver nada para coletar. */
    @Nullable
    public static SampleItem.Data sampleOf(ItemStack target, net.minecraft.util.RandomSource random) {
        List<SampleItem.Liquid> liquids = new ArrayList<>();
        String dna = "";
        SampleItem.Source src;
        if (target.getItem() instanceof DrinkwareItem) {
            src = SampleItem.Source.CUP;
            Drink.Residue r = Drink.residue(target);
            if (r != null && !Drink.filled(target)) {
                liquids.add(liquid(r.coffee(), r.drink()));
                for (Drink.Additive a : r.additives()) liquids.add(liquid(false, a.drink()));
                dna = r.drinker();
            } else if (Drink.filled(target)) {
                // Bebida intacta: só o líquido (ninguém bebeu ainda).
                liquids.add(liquid(Drink.isCoffee(target), Drink.contents(target)));
                for (Drink.Additive a : Drink.additives(target)) liquids.add(liquid(false, a.drink()));
            }
        } else if (target.getItem() instanceof br.com.closelook.item.TablewareItem t && (t.kind.holdsFood()
                || t.kind == br.com.closelook.item.TablewareItem.Kind.CUTLERY)) {
            // Prato, pote ou talher: a comida (e o veneno) vira a primeira fileira, de quadrados no laudo.
            src = SampleItem.Source.FOOD;
            Drink.Residue r = Drink.residue(target);
            if (r != null && !Drink.filled(target)) {
                if (!r.drink().isEmpty()) liquids.add(liquid(false, r.drink()));
                for (Drink.Additive a : r.additives()) liquids.add(liquid(false, a.drink()));
                dna = r.drinker();
            } else if (Drink.filled(target)) {
                liquids.add(liquid(false, Drink.contents(target)));
                for (Drink.Additive a : Drink.additives(target)) liquids.add(liquid(false, a.drink()));
            }
        } else if (target.getItem() instanceof LiquidVesselItem v) {
            src = v.vial ? SampleItem.Source.VIAL : SampleItem.Source.TUBE;
            if (Drink.filled(target)) {
                liquids.add(liquid(Drink.isCoffee(target), Drink.contents(target)));
                if (v.vial) dna = Drink.filler(target);
            }
        } else return null;
        if (liquids.isEmpty() && dna.isEmpty()) return null;
        return new SampleItem.Data(SampleItem.newCode(random), src, liquids, dna);
    }

    private static SampleItem.Liquid liquid(boolean coffee, ItemStack drink) {
        return new SampleItem.Liquid(Liquids.key(coffee, drink), Drink.drinkName(coffee, drink).getString());
    }

    /** Coleta com o coletor da mão: gasta um coletor e entrega a amostra. */
    public static boolean collect(ServerPlayer p, ItemStack collector, ItemStack target) {
        SampleItem.Data d = sampleOf(target, p.getRandom());
        p.level().playSound(null, p.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, 0.7f, 1.4f);
        if (d == null) {
            p.displayClientMessage(Component.translatable("closelook.sample.clean").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        give(p, collector, d);
        return true;
    }

    private static void give(ServerPlayer p, ItemStack collector, SampleItem.Data d) {
        ItemStack sample = new ItemStack(ModItems.SAMPLE.get());
        SampleItem.write(sample, d);
        if (!p.getAbilities().instabuild) collector.shrink(1);
        if (!p.getInventory().add(sample)) p.drop(sample, false);
        p.displayClientMessage(Component.translatable("closelook.sample.collected", d.code()).withStyle(ChatFormatting.GOLD), true);
    }

    /** Coletor numa mão e lupa na outra (ou o coletor e a lupa no inventário de mãos). */
    @Nullable
    public static ItemStack collectorWithMagnifier(Player p) {
        ItemStack main = p.getMainHandItem(), off = p.getOffhandItem();
        boolean mag = MagnifierItem.has(p);
        if (!mag) return null;
        if (main.getItem() instanceof SampleCollectorItem) return main;
        if (off.getItem() instanceof SampleCollectorItem) return off;
        return null;
    }

    public enum PrintResult {OK, NO_TOOLS, NO_ACCESS, NOT_LORE, NO_PRINT, ILLUSTRATIVE}

    /**
     * Amostra de uma digital num papel: só em documentos de lore (marcados pela administração) e só digitais cujo nome
     * a administração gravou. As que um jogador desenha são ilustrativas.
     */
    public static PrintResult fingerprint(ServerPlayer p, DocContext ctx, int page, UUID layerId) {
        ItemStack collector = collectorWithMagnifier(p);
        if (collector == null) return PrintResult.NO_TOOLS;
        var acc = DocumentAccess.resolve(p, ctx);
        Document d = acc == null || !acc.read() ? null : acc.document();
        if (d == null || page < 0 || page >= d.pages().size()) return PrintResult.NO_ACCESS;
        if (!isLore(p, d)) return PrintResult.NOT_LORE;
        DocumentLayer print = null;
        for (DocumentLayer l : d.pages().get(page).layers)
            if (l.id.equals(layerId) && l.kind == DocumentLayer.Kind.SPRITE && l.sprite == DocumentSprite.FINGERPRINT) print = l;
        if (print == null) return PrintResult.NO_PRINT;
        if (!print.printReal || print.printName.isEmpty()) return PrintResult.ILLUSTRATIVE;
        p.level().playSound(null, p.blockPosition(), SoundEvents.BRUSH_GENERIC, SoundSource.PLAYERS, 0.7f, 1.6f);
        give(p, collector, new SampleItem.Data(SampleItem.newCode(p.getRandom()), SampleItem.Source.PRINT, List.of(), print.printName));
        return PrintResult.OK;
    }

    /** Documento de lore: algum objeto de lore aponta para ele (ou para o original de que ele é cópia). */
    public static boolean isLore(ServerPlayer p, Document d) {
        for (LoreObject o : LoreStorage.get(p.server).all())
            if (o.document != null && (o.document.equals(d.id()) || (d.lineage() != null && o.document.equals(d.lineage().root()))))
                return true;
        return false;
    }

    private static final String[] COLOR_PT = {"vermelho", "laranja", "amarelo", "verde", "ciano", "azul", "roxo", "rosa"};
    private static final String[] COLOR_EN = {"red", "orange", "yellow", "green", "cyan", "blue", "purple", "pink"};

    private static String colors(int[] code, boolean pt) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < code.length; i++) {
            if (i > 0) b.append(", ");
            b.append((pt ? COLOR_PT : COLOR_EN)[Math.floorMod(code[i], COLOR_PT.length)]);
        }
        return b.toString();
    }

    /**
     * O laudo como papel do Close Look: título, dados da amostra, o visualizador (imagem) e os códigos escritos. O
     * texto fica travado (só a administração edita); o papel vai para o chão, a parede, o quadro e fichários como
     * qualquer documento. O idioma do texto é o de quem colocou a amostra.
     */
    @Nullable
    public static Document reportDocument(net.minecraft.server.MinecraftServer server, UUID owner, String ownerName, boolean pt,
                                          LabReportItem.Report r) {
        DocumentStorage docs = DocumentStorage.get(server);
        long now = System.currentTimeMillis();
        String hash = null;
        int imgW = 1, imgH = 1;
        try {
            byte[] png = LabVisualizer.png(server, r.colors(), r.dna(), r.source() == SampleItem.Source.FOOD);
            br.com.closelook.document.ImageStore.Prepared img = br.com.closelook.document.ImageStore.prepare(png);
            var info = docs.storeImage(img, owner, now);
            hash = info.hash();
            imgW = Math.max(1, info.width());
            imgH = Math.max(1, info.height());
        } catch (java.io.IOException | br.com.closelook.document.ImageStore.ImageException e) {
            CloseLook.LOGGER.warn("Close Look: visualizador do laudo {} não gerado", r.code(), e);
        }
        // Sem DNA (líquido puro: tubo de ensaio, bebida intacta) é um laudo químico; com DNA, genético.
        boolean genetic = !r.dna().isEmpty();
        String title = (genetic ? (pt ? "Laudo genético " : "Genetic report ") : (pt ? "Laudo químico " : "Chemical report ")) + r.code();
        Document d = new Document(UUID.randomUUID(), br.com.closelook.document.DocumentType.LAB_REPORT, title, owner, ownerName, now);
        br.com.closelook.document.DocumentPage page = br.com.closelook.document.DocumentPage.blank();
        DocumentLayer head = DocumentLayer.text(genetic ? (pt ? "LAUDO GENÉTICO" : "GENETIC REPORT")
                : (pt ? "LAUDO QUÍMICO" : "CHEMICAL REPORT"), 54, 16, 104, false);
        // Na faixa timbrada, entre o "LAB" impresso no papel (até x≈50) e os pontinhos (a partir de x≈146), em preto.
        head.bold = true;
        head.scale = 0.85f;
        head.color = 0x000000;
        page.layers.add(head);
        String date = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(new java.util.Date(r.time()));
        String src = switch (r.source()) {
            case CUP -> pt ? "copo, xícara ou taça" : "cup, mug or glass";
            case FOOD -> pt ? "prato, pote ou talher" : "plate, bowl or cutlery";
            case VIAL -> pt ? "frasco pequeno" : "small vial";
            case TUBE -> pt ? "tubo de ensaio" : "test tube";
            case PRINT -> pt ? "digital" : "fingerprint";
        };
        page.layers.add(DocumentLayer.text((pt ? "Amostra: " : "Sample: ") + r.code() + "\n" + (pt ? "Origem: " : "Source: ") + src + "\n"
                + (pt ? "Análise: " : "Analyzed: ") + date, 10, 40, 172, false));
        float y = 72;
        if (hash != null) {
            // Proporção real da imagem (sem esticar): ocupa a largura, ou encolhe se ficar alta demais.
            float w = 172, h = w * imgH / imgW;
            if (h > 96) {
                h = 96;
                w = h * imgW / imgH;
            }
            page.layers.add(DocumentLayer.image(hash, 10 + (172 - w) / 2, y, w, h));
            y += h + 6;
        }
        StringBuilder body = new StringBuilder();
        if (r.colors().isEmpty() && !genetic) body.append(pt ? "Nenhum líquido." : "No liquid.");
        for (int i = 0; i < r.colors().size(); i++) {
            if (i > 0) body.append("\n");
            body.append(i == 0 ? (r.source() == SampleItem.Source.FOOD ? (pt ? "Comida: " : "Food: ") : (pt ? "Líquido: " : "Liquid: ")) : (pt ? "Mistura " + i + ": " : "Mixed in " + i + ": "))
                    .append(colors(r.colors().get(i), pt));
        }
        if (genetic) body.append(r.colors().isEmpty() ? "" : "\n\n").append("DNA: ").append(Liquids.dnaPretty(r.dna()));
        DocumentLayer bodyLayer = DocumentLayer.text(body.toString(), 10, y, 172, false);
        bodyLayer.align = 1;
        page.layers.add(bodyLayer);
        d.pages().add(page);
        d.setEditLocked(true);
        d.commit(owner, ownerName, now, "lab_report");
        docs.put(d);
        return d;
    }

    /** Papel do laudo pronto para entregar. */
    public static ItemStack reportPaper(net.minecraft.server.MinecraftServer server, UUID owner, String ownerName, boolean pt,
                                        LabReportItem.Report r) {
        Document d = reportDocument(server, owner, ownerName, pt, r);
        if (d == null) return ItemStack.EMPTY;
        ItemStack doc = new ItemStack(ModItems.DOCUMENT.get());
        DocumentItem.bind(doc, d);
        return doc;
    }

    public static boolean portuguese(ServerPlayer p) {
        String lang = p.getLanguage();
        return lang == null || lang.toLowerCase(java.util.Locale.ROOT).startsWith("pt");
    }

    /** Laudo antigo (item): vira o papel do laudo. */
    public static void export(ServerPlayer p, ItemStack reportStack) {
        LabReportItem.Report r = LabReportItem.read(reportStack);
        if (r == null) return;
        ItemStack doc = reportPaper(p.server, p.getUUID(), p.getName().getString(), portuguese(p), r);
        if (doc.isEmpty()) return;
        reportStack.shrink(1);
        if (!p.getInventory().add(doc)) p.drop(doc, false);
    }

    /** Administração: grava um nome (verdadeiro ou falso) como DNA no item da mão (copo, frasco ou amostra). */
    public static boolean setDna(ServerPlayer p, String name) {
        ItemStack held = p.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.getItem() instanceof SampleItem) {
            SampleItem.Data d = SampleItem.read(held);
            if (d == null) return false;
            SampleItem.write(held, new SampleItem.Data(d.code(), d.source(), d.liquids(), name));
            return true;
        }
        if (held.getItem() instanceof DrinkwareItem || held.getItem() instanceof LiquidVesselItem) return Drink.setDnaName(held, name);
        return false;
    }
}
