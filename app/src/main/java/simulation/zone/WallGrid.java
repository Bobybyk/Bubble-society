/*
 *
 * Copyright (c) 2022 Matthieu Le Franc
 *
 * You are prohibited from sharing and distributing this creation without our prior authorization, more specifically:
 *
 * TO PROVIDE A COPY OF OUR GAME TO ANY THIRD PARTY;
 * TO USE THIS CREATION FOR COMMERCIAL PURPOSES;
 * TO USE THIS CREATIONS FOR PROFIT;
 * TO ALLOW ANY THIRD PARTY TO ACCESS TO THIS CREATION IN AN UNFAIR OR ABUSIVE MANNER;
 *
 */
package simulation.zone;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Murs posés sur la carte. La carte est infinie : on ne stocke que les tuiles qui portent un mur,
 * avec leurs PV.
 */
public class WallGrid {

    /** HYPOTHÈSE : PV d'un mur neuf. Les rouges perdent autant de PV qu'ils en retirent. */
    public static final int WALL_MAX_HP = 50;

    /** PV de chaque mur, par case ({@link Cell#of}) */
    private final LongIntMap walls = new LongIntMap();
    private int version = 0;

    /** @return true si un mur a été posé (false si la tuile en portait déjà un). */
    public boolean place(int x, int y) {
        long c = Cell.of(x, y);
        if (walls.containsKey(c)) {
            return false;
        }
        walls.put(c, WALL_MAX_HP);
        version++;
        return true;
    }

    /** @return true si un mur a été retiré. */
    public boolean remove(int x, int y) {
        if (!walls.remove(Cell.of(x, y))) {
            return false;
        }
        version++;
        return true;
    }

    public boolean isWall(int x, int y) {
        return walls.containsKey(Cell.of(x, y));
    }

    boolean isWall(long cell) {
        return walls.containsKey(cell);
    }

    /** PV du mur, 0 s'il n'y a pas de mur. */
    public int hp(int x, int y) {
        return walls.get(Cell.of(x, y), 0);
    }

    int hp(long cell) {
        return walls.get(cell, 0);
    }

    /**
     * Retire des PV à un mur. Un mur à 0 PV disparaît, ce qui peut ouvrir une zone.
     *
     * @return les PV réellement retirés (pour que l'attaquant perde la même quantité).
     */
    public int damage(int x, int y, int amount) {
        long c = Cell.of(x, y);
        int hp = walls.get(c, 0);
        if (hp <= 0 || amount <= 0) {
            return 0;
        }
        int dealt = Math.min(hp, amount);
        if (hp - dealt <= 0) {
            walls.remove(c);
            version++;
        } else {
            walls.put(c, hp - dealt);
        }
        return dealt;
    }

    public int count() {
        return walls.size();
    }

    Set<Long> cells() {
        Set<Long> cells = new LinkedHashSet<>();
        for (long c : walls.keys()) {
            cells.add(c);
        }
        return Collections.unmodifiableSet(cells);
    }

    /** Change à chaque ajout ou disparition de mur : sert à savoir s'il faut recalculer les zones. */
    public int version() {
        return version;
    }
}
