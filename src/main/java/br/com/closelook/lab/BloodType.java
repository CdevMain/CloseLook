package br.com.closelook.lab;

import br.com.closelook.world.Liquids;

/**
 * Tipo de sangue: sai do DNA, então cada pessoa tem sempre o mesmo e o microscópio mostra. O serve para todos, AB recebe
 * de todos; fora isso, só do mesmo tipo.
 */
public enum BloodType {
    O, A, B, AB;

    public static BloodType of(String name) {
        int h = 7;
        for (char c : Liquids.dna(name).toCharArray()) h = h * 31 + c;
        int n = Math.floorMod(h ^ h >>> 11, 100);
        return n < 42 ? O : n < 74 ? A : n < 92 ? B : AB;
    }

    /** Este sangue pode ir para alguém do tipo {@code to}? */
    public boolean suits(BloodType to) {
        return this == O || to == AB || this == to;
    }
}
