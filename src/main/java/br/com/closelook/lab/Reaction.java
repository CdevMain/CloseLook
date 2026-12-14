package br.com.closelook.lab;

import br.com.closelook.world.Liquids;

import java.util.Collection;

/**
 * Química do laboratório, toda em cima do código de cores dos líquidos: cada cor é atacada pela cor oposta da paleta
 * (vermelho × ciano, laranja × azul, amarelo × roxo, verde × rosa). Uma substância com {@link #COLLAPSE} ou mais das
 * seis partes atacadas se desfaz; com menos, perde só essas partes e resiste. O mesmo par dá sempre o mesmo resultado.
 */
public final class Reaction {
    public enum Outcome {STABLE, DAMAGED, DESTROYED}

    /** Tempo (em ticks) do contato até a reação acabar. */
    public static final int DURATION = 20 * 60;
    public static final int COLLAPSE = 4;

    private Reaction() {
    }

    public static int opposite(int color) {
        return Math.floorMod(color + Liquids.PALETTE.length / 2, Liquids.PALETTE.length);
    }

    /** Quais partes do código são atacadas por pelo menos um dos reagentes. */
    public static boolean[] attacked(int[] code, Collection<int[]> reagents) {
        boolean[] out = new boolean[code.length];
        for (int i = 0; i < code.length; i++)
            for (int[] r : reagents)
                for (int c : r) if (c == opposite(code[i])) out[i] = true;
        return out;
    }

    public static Outcome outcome(int[] code, Collection<int[]> reagents) {
        int n = 0;
        for (boolean b : attacked(code, reagents)) if (b) n++;
        return n == 0 ? Outcome.STABLE : n >= COLLAPSE ? Outcome.DESTROYED : Outcome.DAMAGED;
    }

    /** Andamento de 0 a 1, do contato até agora. */
    public static float progress(long since, long now) {
        return since < 0 ? 0 : Math.max(0, Math.min(1, (now - since) / (float) DURATION));
    }
}
