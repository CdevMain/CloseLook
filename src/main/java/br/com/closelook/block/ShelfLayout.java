package br.com.closelook.block;

import br.com.closelook.world.ShelfBooks;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntFunction;

/**
 * Como os livros ficam na prateleira: vizinhos encostam um no outro e, onde sobra espaço, o último de uma fila (ou os
 * dois últimos) pode tombar e se apoiar no vizinho. É sorteado pelo lugar da estante, então fica sempre igual para todos.
 * As medidas são em 1/16, com x para a direita de quem olha, a partir da parede esquerda.
 */
public final class ShelfLayout {
    private static final float WIDTH = BookShelfBlock.COLUMNS * 2;

    /** Centro do livro (y a partir do chão da prateleira), inclinação em graus (positiva: topo para a esquerda) e medidas. */
    public record Place(float x, float y, float angle, float thickness, float height, float depth) {
        /** Quão longe do livro está este ponto, só de lado: 0 se está nele. */
        float miss(double px, double py) {
            double a = Math.toRadians(-angle), dx = px - x, dy = Math.max(-height / 2, Math.min(height / 2, py - y));
            return (float) Math.max(0, Math.abs(dx * Math.cos(a) - dy * Math.sin(a)) - thickness / 2);
        }
    }

    private ShelfLayout() {
    }

    private static float random(long seed, int i) {
        long h = (seed + i * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) & 0xFFFF) / 65536f;
    }

    /** Arruma todos os lugares; {@code null} nos vazios. */
    public static Place[] of(IntFunction<ItemStack> books, long seed) {
        Place[] out = new Place[BookShelfBlock.SLOTS];
        int n = BookShelfBlock.COLUMNS;
        for (int row = 0; row < BookShelfBlock.ROWS; row++) {
            for (int c = 0; c < n; ) {
                if (books.apply(row * n + c).isEmpty()) {
                    c++;
                    continue;
                }
                int end = c;
                while (end < n && !books.apply(row * n + end).isEmpty()) end++;
                run(out, books, row * n, c, end, seed * 31 + row * 7919L + c * 104729L + end);
                c = end;
            }
        }
        return out;
    }

    /** Uma fila sem buracos, dos lugares {@code from} a {@code to} (sem incluir). */
    private static void run(Place[] out, IntFunction<ItemStack> books, int base, int from, int to, long seed) {
        int count = to - from;
        float room = (to == BookShelfBlock.COLUMNS ? WIDTH : to * 2 + 2) - from * 2;
        for (int i = from; i < to; i++) room -= ShelfBooks.thickness(books.apply(base + i));
        // para tombar é preciso ter em que se apoiar: um vizinho em pé ou a parede
        int lean = count + (from == 0 ? 1 : 0) < 2 || random(seed, 1) < 0.3f ? 0 : count >= 4 && random(seed, 2) < 0.45f ? 2 : 1;
        float angle = 0;
        if (lean > 0) {
            float tall = 0;
            for (int i = to - lean; i < to; i++) tall = Math.max(tall, ShelfBooks.height(books.apply(base + i)));
            angle = Math.min(6 + random(seed, 3) * 9, (float) Math.toDegrees(Math.asin(Math.max(0, Math.min(0.5, (room - 0.15) / (tall + 0.1))))));
            if (angle < 2.5f) angle = 0;
        }
        double a = Math.toRadians(angle), sin = Math.sin(a), cos = Math.cos(a);
        float x = from * 2;
        boolean first = true;
        for (int i = from; i < to; i++) {
            ItemStack s = books.apply(base + i);
            float t = ShelfBooks.thickness(s), h = ShelfBooks.height(s), d = ShelfBooks.depth(s);
            if (i < to - lean || angle == 0) {
                out[base + i] = new Place(x + t / 2, h / 2, 0, t, h, d);
                x += t;
                continue;
            }
            // o pé afasta do vizinho e o topo encosta nele; o segundo tombado encosta no primeiro
            x += first ? (float) (h * sin) : 0;
            first = false;
            out[base + i] = new Place((float) (x + t / 2 * cos - h / 2 * sin), (float) (t / 2 * sin + h / 2 * cos), angle, t, h, d);
            x += (float) (t / cos);
        }
    }
}
