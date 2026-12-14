package br.com.closelook.client.lab;

import br.com.closelook.client.screen.CloseLookUi;
import br.com.closelook.lab.BloodType;
import br.com.closelook.lab.Chemistry;
import br.com.closelook.lab.Lab;
import br.com.closelook.registry.ModItems;
import br.com.closelook.world.Drink;
import br.com.closelook.world.Liquids;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * O guia médico aberto: duas páginas de papel, marcadores coloridos dos capítulos na borda e, em cada assunto, o desenho
 * do que entra e do que sai. Lembra a última página. Setas, roda do mouse ou clique no canto viram a folha.
 */
public class MedicalGuideScreen extends Screen {
    private static final int W = 384, H = 232, PAGE = 178, TEXT = 150, INK = 0xFF2E2A24, SOFT = 0xFF7A6E5A, RED = 0xFFA8342C, LEATHER = 0xFF1C5A54;
    private static int at;

    // ------------------------------------------------------------------ o conteúdo

    private interface Block {
        int draw(MedicalGuideScreen s, GuiGraphics g, int x, int y);
    }

    private record Chapter(String id, int color, ItemStack icon, List<List<Block>> pages) {
    }

    private static Component text(String key) {
        return Component.translatable("closelook.med." + key);
    }

    private static Block title(String key) {
        return (s, g, x, y) -> {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            float k = Math.min(1.4f, TEXT / (float) s.font.width(text(key)));
            g.pose().scale(k, k, 1);
            g.drawString(s.font, text(key), 0, 0, RED, false);
            g.pose().popPose();
            g.fill(x, y + 14, x + TEXT, y + 15, 0xFFC9A45A);
            g.fill(x, y + 16, x + TEXT / 2, y + 17, 0x60C9A45A);
            return y + 22;
        };
    }

    private static Block head(String key) {
        return (s, g, x, y) -> {
            g.drawString(s.font, text(key).copy().withStyle(net.minecraft.ChatFormatting.BOLD), x, y + 2, 0xFF1C5A54, false);
            return y + 13;
        };
    }

    private static Block p(String key) {
        return (s, g, x, y) -> s.lines(g, text(key), x, y, TEXT, INK) + 4;
    }

    /** Passo numerado, com a bolinha do número. */
    private static Block step(int n, String key) {
        return (s, g, x, y) -> {
            g.fill(x + 1, y - 1, x + 10, y + 9, RED);
            g.fill(x, y, x + 11, y + 8, RED);
            String t = String.valueOf(n);
            g.drawString(s.font, t, x + 6 - s.font.width(t) / 2, y, 0xFFFFF6E4, false);
            return Math.max(y + 11, s.lines(g, text(key), x + 15, y, TEXT - 15, INK) + 3);
        };
    }

    private static Block tip(String key) {
        return (s, g, x, y) -> {
            int h = s.font.split(text(key), TEXT - 12).size() * 9 + 7;
            g.fill(x, y, x + TEXT, y + h, 0x30C9A45A);
            g.fill(x, y, x + 2, y + h, 0xFFC9A45A);
            s.lines(g, text(key), x + 7, y + 4, TEXT - 12, 0xFF5A4A2C);
            return y + h + 5;
        };
    }

    /** Desenho do que acontece: itens em quadrinhos, com "+" e ">" entre eles. */
    private static Block flow(Object... parts) {
        return (s, g, x, y) -> {
            int w = 0;
            for (Object o : parts) w += o instanceof ItemStack ? 22 : 11;
            int cx = x + (TEXT - w) / 2;
            for (Object o : parts) {
                if (o instanceof ItemStack i) {
                    g.fill(cx + 1, y + 1, cx + 22, y + 22, 0x30000000);
                    g.fill(cx, y, cx + 20, y + 20, 0xFFFBF5E4);
                    g.renderOutline(cx, y, 20, 20, 0xFFB8A67E);
                    g.renderItem(i, cx + 2, y + 2);
                    s.hover(i, cx, y, 20, 20);
                    cx += 22;
                } else {
                    String t = o.equals(">") ? "\u2192" : String.valueOf(o);
                    g.drawString(s.font, t, cx + (10 - s.font.width(t)) / 2, y + 6, SOFT, false);
                    cx += 11;
                }
            }
            return y + 27;
        };
    }

    private static Block picture(ItemStack i, float scale) {
        return (s, g, x, y) -> {
            int side = (int) (16 * scale);
            g.pose().pushPose();
            g.pose().translate(x + (TEXT - side) / 2f, y, 0);
            g.pose().scale(scale, scale, 1);
            g.renderItem(i, 0, 0);
            g.pose().popPose();
            return y + side + 6;
        };
    }

    /** As cores que se atacam, par a par. */
    private static Block opposites() {
        return (s, g, x, y) -> {
            for (int i = 0; i < 4; i++) {
                int cx = x + (i % 2) * 78 + 8, cy = y + i / 2 * 16;
                chip(g, cx, cy, Liquids.PALETTE[i]);
                g.drawString(s.font, "\u00D7", cx + 17, cy + 2, RED, false);
                chip(g, cx + 26, cy, Liquids.PALETTE[i + 4]);
            }
            return y + 35;
        };
    }

    private static void chip(GuiGraphics g, int x, int y, int rgb) {
        g.fill(x + 1, y, x + 11, y + 12, 0xFF000000 | rgb);
        g.fill(x, y + 1, x + 12, y + 11, 0xFF000000 | rgb);
        g.fill(x + 2, y + 2, x + 5, y + 4, 0x90FFFFFF);
    }

    /** Quem pode dar sangue a quem. */
    private static Block blood() {
        return (s, g, x, y) -> {
            BloodType[] all = BloodType.values();
            int side = 22, left = x + (TEXT - side * 5) / 2;
            g.drawString(s.font, text("blood.table"), x + (TEXT - s.font.width(text("blood.table"))) / 2, y, SOFT, false);
            y += 12;
            for (int r = 0; r <= 4; r++)
                for (int c = 0; c <= 4; c++) {
                    int px = left + c * side, py = y + r * 15;
                    if (r == 0 && c == 0) continue;
                    boolean head = r == 0 || c == 0, ok = !head && all[r - 1].suits(all[c - 1]);
                    g.fill(px, py, px + side - 1, py + 14, head ? 0xFF8E2A24 : ok ? 0xFFCFE3B8 : 0xFFEBCDBF);
                    String t = r == 0 ? all[c - 1].name() : c == 0 ? all[r - 1].name() : ok ? "\u2714" : "\u2716";
                    g.drawString(s.font, t, px + (side - 1 - s.font.width(t)) / 2, py + 3, head ? 0xFFFFF1E2 : ok ? 0xFF3E7A2A : 0xFFA8342C, false);
                }
            return y + 79;
        };
    }

    private static ItemStack of(net.minecraft.world.level.ItemLike i) {
        return new ItemStack(i);
    }

    private static ItemStack tube(ItemStack in) {
        ItemStack t = of(ModItems.TEST_TUBE.get());
        Drink.fill(t, in);
        return t;
    }

    private static ItemStack with(net.minecraft.world.item.Item vessel, ItemStack in) {
        ItemStack t = of(vessel);
        Drink.fill(t, in);
        return t;
    }

    private static List<Chapter> chapters;

    private static List<Chapter> chapters() {
        if (chapters != null) return chapters;
        ItemStack potion = PotionUtils.setPotion(of(Items.POTION), Potions.POISON), water = PotionUtils.setPotion(of(Items.POTION), Potions.WATER);
        ItemStack poison = Chemistry.extract(List.of(new MobEffectInstance(MobEffects.POISON, 900))), speed = Chemistry.extract(List.of(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 900)));
        ItemStack both = Chemistry.extract(List.of(new MobEffectInstance(MobEffects.POISON, 900), new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 900)));
        ItemStack cure = Chemistry.antidote(List.of(MobEffects.POISON)), base = Chemistry.base(), blood = Chemistry.fromKey("closelook:blood");
        br.com.closelook.lab.Virus v = new br.com.closelook.lab.Virus("", br.com.closelook.lab.Virus.Shape.SPHERE, 3, 2, 0, 8, 2, "Close Look");
        ItemStack culture = Chemistry.culture(v, List.of(MobEffects.POISON)), vaccine = Chemistry.vaccine(v);
        ItemStack syringe = of(Lab.SYRINGE.get()), slide = of(Lab.SLIDE.get()), red = of(Lab.SLIDE.get());
        br.com.closelook.lab.SlideItem.setSample(red, new br.com.closelook.item.SampleItem.Data("A-1", br.com.closelook.item.SampleItem.Source.BLOOD, List.of(), "Close Look"));
        ItemStack pill = with(Lab.PILL.get(), cure), bottle = of(Lab.PILL_BOTTLE.get()), green = of(Lab.PILL_BOTTLE.get()), syrup = of(Lab.SYRUP_BOTTLE.get());
        br.com.closelook.lab.MedicineItem.put(bottle, pill.copyWithCount(12));
        br.com.closelook.lab.MedicineItem.put(green, pill.copyWithCount(12));
        ((net.minecraft.world.item.DyeableLeatherItem) green.getItem()).setColor(green, 0x3F9A48);
        return chapters = List.of(
                new Chapter("extract", 0xFFD07A2A, of(Lab.BURNER_ITEM.get()), List.of(
                        List.of(title("extract"), flow(of(ModItems.TEST_TUBE.get()), "+", potion, ">", tube(potion)), step(1, "extract.1"),
                                flow(tube(potion), "+", of(Lab.GAS_CANISTER.get()), of(Lab.BURNER_ITEM.get()), ">", tube(poison)), step(2, "extract.2"), step(3, "extract.3"), tip("extract.tip")),
                        List.of(title("split"), flow(tube(both), "+", of(Lab.CENTRIFUGE_ITEM.get()), ">", tube(poison), "+", tube(speed)), p("split.1"),
                                head("split.code"), p("split.2"), tip("split.tip")))),
                new Chapter("mix", 0xFF7A4AA8, of(Lab.DROPPER.get()), List.of(
                        List.of(title("mix"), flow(tube(poison), "+", tube(speed), ">", tube(both)), p("mix.1"), head("mix.fight"), opposites(), p("mix.2")),
                        List.of(title("stir"), flow(tube(poison), "+", tube(poison), ">", tube(poison)), p("stir.1"), flow(tube(poison), "+", water, ">", tube(poison)), p("stir.2"), tip("stir.tip")))),
                new Chapter("medicine", 0xFF2F8A5A, bottle, List.of(
                        List.of(title("cure"), flow(of(Items.MILK_BUCKET), ">", of(Lab.BURNER_ITEM.get()), ">", tube(base)), p("cure.1"), flow(tube(base), "+", tube(poison), ">", tube(cure)), p("cure.2"), tip("cure.tip")),
                        List.of(title("pack"), flow(tube(cure), "+", of(Items.SUGAR), "+", of(Lab.PILL_PRESS_ITEM.get()), ">", pill.copyWithCount(4)), p("pack.1"),
                                flow(pill, ">", bottle, "", tube(cure), ">", syrup), p("pack.2"), flow(bottle, "+", of(Items.GREEN_DYE), ">", green), p("pack.3")))),
                new Chapter("syringe", 0xFF3A7CB8, syringe, List.of(
                        List.of(title("syringe"), picture(with(Lab.SYRINGE.get(), cure), 3), step(1, "syringe.1"), step(2, "syringe.2"), step(3, "syringe.3")),
                        List.of(title("draw"), flow(syringe, ">", with(Lab.SYRINGE.get(), blood)), p("draw.1"), head("draw.uses"), flow(with(Lab.SYRINGE.get(), blood), ">", red), p("draw.2"), tip("draw.tip")))),
                new Chapter("blood", 0xFFA8242C, red, List.of(
                        List.of(title("blood"), p("blood.1"), blood(), p("blood.2")),
                        List.of(title("give"), head("give.good"), p("give.1"), head("give.bad"), p("give.2"), head("give.carry"), p("give.3"), tip("give.tip")))),
                new Chapter("disease", 0xFF6E8F4A, of(Items.PAPER), List.of(
                        List.of(title("disease"), p("disease.1"), step(1, "disease.2"), step(2, "disease.3"), step(3, "disease.4")),
                        List.of(title("paper"), flow(of(Items.WRITABLE_BOOK), ">", of(Items.PAPER), ">", of(Items.PLAYER_HEAD)), p("paper.1"), p("paper.2"), tip("paper.tip")))),
                new Chapter("microscope", 0xFF5A6A78, of(Lab.MICROSCOPE_ITEM.get()), List.of(
                        List.of(title("microscope"), flow(tube(poison), "+", slide, ">", of(Lab.MICROSCOPE_ITEM.get())), p("microscope.1"), p("microscope.2")),
                        List.of(title("slides"), flow(slide, "+", slide, ">", slide), p("slides.1"), p("slides.2"), tip("slides.tip")))),
                new Chapter("virus", 0xFF9A3A9A, tube(culture), List.of(
                        List.of(title("virus"), p("virus.1"), step(1, "virus.2"), step(2, "virus.3"), step(3, "virus.4"), flow(tube(poison), "+", slide, ">", of(Lab.MICROSCOPE_ITEM.get()), ">", tube(culture))),
                        List.of(title("traits"), p("traits.1"), p("traits.2"), p("traits.3"), p("traits.4"), p("traits.5")),
                        List.of(title("fight"), p("fight.1"), flow(tube(blood), ">", of(Lab.BURNER_ITEM.get()), ">", tube(poison), "+", tube(base), ">", tube(cure)), p("fight.2"), p("fight.3")),
                        List.of(title("vaccine"), flow(tube(culture), "+", tube(base), ">", tube(vaccine)), p("vaccine.1"), p("vaccine.2"), tip("vaccine.tip")))));
    }

    /** Todas as páginas, depois da abertura (duas: a folha de rosto e o índice). */
    private static List<List<Block>> pages() {
        List<List<Block>> out = new ArrayList<>();
        for (Chapter c : chapters()) out.addAll(c.pages);
        return out;
    }

    private static int first(int chapter) {
        int n = 2;
        for (int i = 0; i < chapter; i++) n += chapters().get(i).pages.size();
        return n;
    }

    // ------------------------------------------------------------------ a tela

    @Nullable
    private final Screen back;
    private long turnedAt;
    private int turned;
    private ItemStack pointed = ItemStack.EMPTY;
    private double mx, my;

    private MedicalGuideScreen(@Nullable Screen back) {
        super(Component.translatable("item.closelook.medical_guide"));
        this.back = back;
    }

    /** {@code chapter} vazio: onde a leitura parou. */
    public static void open(@Nullable Screen back, String chapter) {
        for (int i = 0; i < chapters().size(); i++) if (chapters().get(i).id.equals(chapter)) at = first(i);
        Minecraft.getInstance().setScreen(new MedicalGuideScreen(back));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.9f));
    }

    /** Para fotos e testes: abre nesta página (par). */
    public static void show(int page) {
        at = page;
        Minecraft.getInstance().setScreen(new MedicalGuideScreen(null));
    }

    public static int total() {
        return pages().size() + 2;
    }

    private void go(int to) {
        int max = (total() - 1) / 2 * 2;
        to = Math.max(0, Math.min(max, to / 2 * 2));
        if (to == at) return;
        turned = to > at ? 1 : -1;
        turnedAt = net.minecraft.Util.getMillis();
        at = to;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1));
    }

    /** O livro encolhe inteiro em telas pequenas, para nada ficar de fora. */
    private float scale() {
        return Math.min(1, Math.min((width - 8) / (float) (W + 26), (height - 8) / (float) H));
    }

    private int lines(GuiGraphics g, Component c, int x, int y, int w, int color) {
        for (var l : font.split(c, w)) {
            g.drawString(font, l, x, y, color, false);
            y += 9;
        }
        return y;
    }

    private void hover(ItemStack s, int x, int y, int w, int h) {
        if (CloseLookUi.inside(mx, my, x, y, w, h)) pointed = s;
    }

    @Override
    public void render(GuiGraphics g, int rawX, int rawY, float pt) {
        renderBackground(g);
        float k = scale();
        float ox = (width - W * k) / 2, oy = (height - H * k) / 2;
        mx = (rawX - ox) / k;
        my = (rawY - oy) / k;
        pointed = ItemStack.EMPTY;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(ox, oy, 0);
        pose.scale(k, k, 1);
        tabs(g);
        // capa, miolo e as duas folhas
        g.fill(4, 5, W + 4, H + 5, 0x60000000);
        g.fill(0, 0, W, H, LEATHER);
        g.renderOutline(2, 2, W - 4, H - 4, 0xFFC9A45A);
        for (int i = 0; i < 3; i++) g.fill(7 - i, 7 + i, W - 7 + i, H - 5 - 2 + i, i % 2 == 0 ? 0xFFD8CBA6 : 0xFFE6DBBC);
        sheet(g, W / 2 - PAGE, true);
        sheet(g, W / 2, false);
        page(g, at, W / 2 - PAGE + 14);
        page(g, at + 1, W / 2 + 14);
        float t = Math.min(1, (net.minecraft.Util.getMillis() - turnedAt) / 220f);
        if (t < 1) {
            // a folha que está virando
            double a = Math.cos(t * Math.PI) * turned;
            int edge = W / 2 + (int) (PAGE * a), from = Math.min(W / 2, edge), to = Math.max(W / 2, edge);
            pose.pushPose();
            pose.translate(0, 0, 300);
            g.fill(from, 8, to, H - 8, 0xFFF1E8CF);
            g.fill(edge - 1, 8, edge + 1, H - 8, 0x50000000);
            pose.popPose();
        }
        arrow(g, true);
        arrow(g, false);
        pose.popPose();
        super.render(g, rawX, rawY, pt);
        if (!pointed.isEmpty()) g.renderTooltip(font, pointed.getHoverName(), rawX, rawY);
        int tab = tabAt(mx, my);
        if (tab >= 0) g.renderTooltip(font, text("ch." + chapters().get(tab).id), rawX, rawY);
    }

    private static void sheet(GuiGraphics g, int x, boolean left) {
        g.fill(x, 8, x + PAGE, H - 8, 0xFFF4ECD6);
        // a dobra no meio
        for (int i = 0; i < 12; i++) {
            int px = left ? x + PAGE - 1 - i : x + i;
            g.fill(px, 8, px + 1, H - 8, (int) (70 * Math.pow(1 - i / 12.0, 2)) << 24 | 0x4A3A20);
        }
        g.fill(left ? x : x + PAGE - 1, 8, left ? x + 1 : x + PAGE, H - 8, 0x30806A40);
    }

    private void page(GuiGraphics g, int n, int x) {
        if (n == 0) {
            cover(g, x);
            return;
        }
        if (n == 1) {
            index(g, x);
            return;
        }
        var all = pages();
        if (n - 2 >= all.size()) return;
        int y = 18;
        for (Block b : all.get(n - 2)) y = b.draw(this, g, x, y);
        lowest = Math.max(lowest, y);
        String num = String.valueOf(n - 1);
        g.drawString(font, num, x + (TEXT - font.width(num)) / 2, H - 20, SOFT, false);
    }

    /** Até onde o texto já desceu (para conferir se cabe na folha). */
    public static int lowest;
    public static final int BOTTOM = H - 22;

    private void cover(GuiGraphics g, int x) {
        int cx = x + TEXT / 2;
        g.renderOutline(x - 4, 18, TEXT + 8, H - 40, 0xFFC9A45A);
        g.fill(cx - 9, 42, cx + 9, 96, 0xFFB03028);
        g.fill(cx - 27, 60, cx + 27, 78, 0xFFB03028);
        g.fill(cx - 9, 42, cx - 7, 60, 0x40FFFFFF);
        g.fill(cx - 27, 60, cx - 9, 62, 0x40FFFFFF);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, 112, 0);
        float k = Math.min(2, (TEXT - 8) / (float) font.width(title));
        pose.scale(k, k, 1);
        g.drawString(font, title, -font.width(title) / 2, 0, INK, false);
        pose.popPose();
        int y = 138;
        for (var l : font.split(text("cover"), TEXT - 16)) {
            g.drawString(font, l, cx - font.width(l) / 2, y, SOFT, false);
            y += 10;
        }
    }

    private static final int ROW = 20;

    private void index(GuiGraphics g, int x) {
        int y = title("index").draw(this, g, x, 18);
        for (int i = 0; i < chapters().size(); i++) {
            Chapter c = chapters().get(i);
            boolean over = CloseLookUi.inside(mx, my, x - 2, y, TEXT + 4, ROW);
            if (over) g.fill(x - 2, y, x + TEXT + 2, y + ROW - 1, 0x28C9A45A);
            g.fill(x, y + 2, x + 2, y + ROW - 3, c.color);
            g.renderItem(c.icon, x + 5, y + 1);
            Component name = text("ch." + c.id);
            g.drawString(font, name, x + 26, y + 6, over ? RED : INK, false);
            String n = String.valueOf(first(i) - 1);
            int from = x + 30 + font.width(name), to = x + TEXT - 4 - font.width(n);
            for (int d = from; d < to; d += 4) g.fill(d, y + 12, d + 1, y + 13, 0x80806A40);
            g.drawString(font, n, x + TEXT - font.width(n), y + 6, SOFT, false);
            y += ROW;
        }
    }

    private static final int TAB = 22;

    private void tabs(GuiGraphics g) {
        for (int i = 0; i < chapters().size(); i++) {
            Chapter c = chapters().get(i);
            int from = first(i), y = 12 + i * (TAB + 3);
            boolean here = at >= from && at < from + c.pages.size() || at + 1 >= from && at + 1 < from + c.pages.size(), over = tabAt(mx, my) == i;
            int out = here ? 22 : over ? 20 : 16;
            g.fill(W - 2, y + 1, W + out + 1, y + TAB + 1, 0x50000000);
            g.fill(W - 2, y, W + out, y + TAB, c.color);
            g.fill(W - 2, y, W + out, y + 1, 0x50FFFFFF);
            g.pose().pushPose();
            g.pose().translate(W + out - 15, y + 5, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.renderItem(c.icon, 0, 0);
            g.pose().popPose();
        }
    }

    private static int tabAt(double x, double y) {
        for (int i = 0; i < chapters().size(); i++) if (CloseLookUi.inside(x, y, W, 12 + i * (TAB + 3), 23, TAB)) return i;
        return -1;
    }

    private boolean overArrow(boolean left) {
        return CloseLookUi.inside(mx, my, left ? 12 : W - 36, H - 28, 24, 18);
    }

    private void arrow(GuiGraphics g, boolean left) {
        if (left ? at == 0 : at + 2 >= total()) return;
        int c = overArrow(left) ? RED : SOFT, x = left ? 18 : W - 30, y = H - 20;
        g.fill(x, y + 3, x + 12, y + 5, c);
        for (int i = 0; i < 4; i++) {
            int px = left ? x + i : x + 11 - i;
            g.fill(px, y + 3 - i, px + 1, y + 5 + i, c);
        }
    }

    @Override
    public boolean mouseClicked(double rawX, double rawY, int button) {
        float k = scale();
        mx = (rawX - (width - W * k) / 2) / k;
        my = (rawY - (height - H * k) / 2) / k;
        if (button != 0) return super.mouseClicked(rawX, rawY, button);
        int tab = tabAt(mx, my);
        if (tab >= 0) go(first(tab));
        else if (overArrow(true)) go(at - 2);
        else if (overArrow(false)) go(at + 2);
        else if (at == 0 && mx > W / 2.0 + 10 && mx < W - 16 && my >= 40 && my < 40 + ROW * chapters().size()) go(first((int) ((my - 40) / ROW)));
        else return super.mouseClicked(rawX, rawY, button);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double by) {
        go(at + (by < 0 ? 2 : -2));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 263 || key == 266) go(at - 2);
        else if (key == 262 || key == 267) go(at + 2);
        else if (minecraft.options.keyInventory.matches(key, scan)) onClose();
        else return super.keyPressed(key, scan, mods);
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
