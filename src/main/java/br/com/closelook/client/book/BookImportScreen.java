package br.com.closelook.client.book;

import br.com.closelook.client.document.ClientImages;
import br.com.closelook.client.screen.CloseLookButton;
import br.com.closelook.client.screen.CloseLookUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Importar um livro: cola o link do Project Gutenberg, confere a capa e escolhe até que página trazer. */
public class BookImportScreen extends Screen {
    private enum Step {LINK, READING, CHOOSE, IMPORTING, DONE}

    private Step step = Step.LINK;
    private String link = "", upTo = "", error = "";
    private CompoundTag info = new CompoundTag();
    private int done, total;
    private CompoundTag result = new CompoundTag();

    public BookImportScreen() {
        super(Component.translatable("closelook.book.import.title"));
    }

    private int left() {
        return width / 2 - 150;
    }

    private int top() {
        return Math.max(10, height / 2 - 90);
    }

    @Override
    protected void init() {
        int x = left(), y = top();
        switch (step) {
            case LINK -> {
                EditBox box = new EditBox(font, x, y + 44, 300, 18, Component.translatable("closelook.book.import.link"));
                box.setMaxLength(300);
                box.setValue(link);
                box.setHint(Component.literal("https://www.gutenberg.org/ebooks/..."));
                box.setResponder(s -> link = s);
                addRenderableWidget(box);
                setInitialFocus(box);
                addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.book.import.read"), b -> inspect()).bounds(x, y + 72, 146, 20).build());
                addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x + 154, y + 72, 146, 20).build());
            }
            case CHOOSE -> {
                EditBox box = new EditBox(font, x + 116, y + 108, 60, 18, Component.translatable("closelook.book.import.upto"));
                box.setMaxLength(8);
                box.setValue(upTo);
                box.setHint(Component.literal(info.getString("last")));
                box.setResponder(s -> upTo = s);
                addRenderableWidget(box);
                addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.book.import.part"), b -> {
                    if (!upTo.isBlank()) begin(upTo);
                    else error = "closelook.book.error.page";
                }).bounds(x + 182, y + 107, 118, 20).build());
                addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.book.import.whole"), b -> begin("")).bounds(x + 116, y + 134, 184, 20).build());
                addRenderableWidget(CloseLookButton.builder(Component.translatable("closelook.book.import.other"), b -> to(Step.LINK)).bounds(x + 116, y + 158, 184, 20).build());
            }
            case DONE -> addRenderableWidget(CloseLookButton.builder(Component.translatable("gui.done"), b -> onClose()).bounds(width / 2 - 60, y + 110, 120, 20).build());
            default -> {
            }
        }
    }

    private void to(Step s) {
        step = s;
        rebuildWidgets();
    }

    private void inspect() {
        error = "";
        CompoundTag t = new CompoundTag();
        t.putString("link", link.trim());
        ClientBooks.send("inspect", t);
        to(Step.READING);
    }

    private void begin(String page) {
        error = "";
        done = total = 0;
        CompoundTag t = new CompoundTag();
        t.putString("upto", page.trim());
        ClientBooks.send("import", t);
        to(Step.IMPORTING);
    }

    void fail(String key) {
        error = key;
        to(step == Step.IMPORTING ? Step.CHOOSE : Step.LINK);
    }

    void receive(CompoundTag t) {
        switch (t.getString("kind")) {
            case "info" -> {
                info = t;
                to(Step.CHOOSE);
            }
            case "progress" -> {
                done = t.getInt("done");
                total = t.getInt("total");
            }
            case "done" -> {
                result = t;
                to(Step.DONE);
            }
            default -> {
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        int x = left(), y = top();
        CloseLookUi.folder(g, x - 14, y - 10, 328, step == Step.LINK ? error.isEmpty() ? 112 : 130 : 200);
        g.drawCenteredString(font, title, width / 2, y, 0xFFE9D8B0);
        switch (step) {
            case LINK -> {
                g.drawWordWrap(font, Component.translatable("closelook.book.import.hint"), x, y + 18, 300, 0xFFC9B893);
            }
            case READING -> g.drawCenteredString(font, Component.translatable("closelook.book.import.reading"), width / 2, y + 70, 0xFFE9D8B0);
            case CHOOSE -> {
                cover(g, x, y + 20, 104, 158);
                g.drawWordWrap(font, Component.literal(info.getString("title")), x + 116, y + 20, 184, 0xFFFFF0CF);
                int ty = y + 24 + font.split(Component.literal(info.getString("title")), 184).size() * 9;
                g.drawString(font, font.plainSubstrByWidth(info.getString("author"), 184), x + 116, ty, 0xFFC9B893);
                g.drawString(font, Component.translatable("closelook.book.import.count", info.getInt("pages"), info.getString("last"), info.getInt("images")),
                        x + 116, ty + 12, 0xFF9C8B6B);
                if (info.getInt("limit") >= 0)
                    g.drawString(font, Component.translatable("closelook.book.import.used", info.getInt("used"), info.getInt("limit")), x + 116, ty + 24,
                            info.getInt("used") >= info.getInt("limit") ? 0xFFE0A050 : 0xFF9C8B6B);
                g.drawString(font, Component.translatable("closelook.book.import.upto"), x + 116, y + 96, 0xFFC9B893);
            }
            case IMPORTING -> {
                g.drawCenteredString(font, Component.translatable("closelook.book.import.working"), width / 2, y + 56, 0xFFE9D8B0);
                g.fill(x + 30, y + 74, x + 270, y + 84, 0xFF0E0A07);
                if (total > 0) {
                    g.fill(x + 31, y + 75, x + 31 + 238 * done / total, y + 83, 0xFFC08A3E);
                    g.drawCenteredString(font, Component.translatable("closelook.book.import.progress", done, total), width / 2, y + 92, 0xFF9C8B6B);
                }
                g.drawCenteredString(font, Component.translatable("closelook.book.import.can_close"), width / 2, y + 110, 0xFF7C6D55);
            }
            case DONE -> {
                g.drawCenteredString(font, Component.translatable("closelook.book.done", result.getString("title"), result.getInt("pages")).getString().length() > 60
                        ? Component.translatable("closelook.book.done_short", result.getInt("pages"))
                        : Component.translatable("closelook.book.done", result.getString("title"), result.getInt("pages")), width / 2, y + 60, 0xFFE9D8B0);
                if (result.getInt("missing") > 0)
                    g.drawCenteredString(font, Component.translatable("closelook.book.import.missing", result.getInt("missing")), width / 2, y + 78, 0xFFE0A050);
            }
        }
        if (!error.isEmpty()) g.drawCenteredString(font, Component.translatable(error), width / 2, y + (step == Step.LINK ? 104 : 180), 0xFFFF7A6A);
        super.render(g, mx, my, pt);
    }

    private void cover(GuiGraphics g, int x, int y, int w, int h) {
        String hash = info.getString("cover");
        ClientImages.Entry e = hash.isEmpty() ? null : ClientImages.get(hash, null);
        if (e == null || e.state != ClientImages.State.READY) {
            g.fill(x, y, x + w, y + h, 0xFF4A3524);
            return;
        }
        float k = Math.min(w / (float) e.width, h / (float) e.height);
        int iw = (int) (e.width * k), ih = (int) (e.height * k);
        g.fill(x + (w - iw) / 2 - 1, y - 1, x + (w + iw) / 2 + 1, y + ih + 1, 0xFF000000);
        g.blit(e.texture, x + (w - iw) / 2, y, iw, ih, 0, 0, e.width, e.height, e.width, e.height);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == 257 || key == 335) && step == Step.LINK) {
            inspect();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
