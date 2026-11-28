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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Une zone : un ensemble de tuiles libres entièrement entouré de murs. Elle est calculée par
 * {@link ZoneDetector} à partir de la {@link WallGrid} ; sa forme est quelconque.
 */
public class Zone {

    /** HYPOTHÈSE : une boule par tranche de 4 tuiles intérieures (minimum 1). */
    public static final int TILES_PER_BALL = 4;

    private final int id;
    private final Set<Long> interior;
    private final Set<Long> border;
    private final WallGrid walls;
    private final double centerX;
    private final double centerY;
    private ZoneType type;
    private final List<ZoneOccupant> occupants = new ArrayList<>();

    Zone(int id, Set<Long> interior, Set<Long> border, WallGrid walls, ZoneType type) {
        this.id = id;
        this.interior = Collections.unmodifiableSet(interior);
        this.border = Collections.unmodifiableSet(border);
        this.walls = walls;
        this.type = type;
        double sx = 0;
        double sy = 0;
        for (long c : interior) {
            sx += Cell.x(c);
            sy += Cell.y(c);
        }
        this.centerX = sx / interior.size();
        this.centerY = sy / interior.size();
    }

    public int id() {
        return id;
    }

    public ZoneType getType() {
        return type;
    }

    /** Assigné par le joueur (ou par la conversion rouge, côté comportements). */
    public void setType(ZoneType type) {
        this.type = type;
    }

    /** Nombre de tuiles intérieures. */
    public int size() {
        return interior.size();
    }

    /** Nombre de boules que la zone peut accueillir, proportionnel à sa taille. */
    public int capacity() {
        return Math.max(1, size() / TILES_PER_BALL);
    }

    public boolean isFull() {
        return occupants.size() >= capacity();
    }

    /** Coordonnées en tuiles. */
    public boolean contains(int x, int y) {
        return interior.contains(Cell.of(x, y));
    }

    public double centerX() {
        return centerX;
    }

    public double centerY() {
        return centerY;
    }

    /** PV de la zone : somme des PV des murs qui la bordent. 0 si un mur a été détruit. */
    public int hp() {
        int sum = 0;
        for (long c : border) {
            int h = walls.hp(c);
            if (h == 0) {
                return 0;
            }
            sum += h;
        }
        return sum;
    }

    /** Tuiles des murs qui bordent la zone (cibles d'attaque possibles). */
    public Set<Long> borderCells() {
        return border;
    }

    public Set<Long> interiorCells() {
        return interior;
    }

    public List<ZoneOccupant> occupants() {
        return Collections.unmodifiableList(occupants);
    }

    /** @return false si la zone est pleine. */
    public boolean tryEnter(ZoneOccupant ball) {
        if (occupants.contains(ball)) {
            return true;
        }
        if (isFull()) {
            return false;
        }
        occupants.add(ball);
        return true;
    }

    public boolean leave(ZoneOccupant ball) {
        return occupants.remove(ball);
    }

    /** Expulse {@code out} pour faire entrer {@code in} (bleu qui chasse un vert). */
    public boolean replace(ZoneOccupant out, ZoneOccupant in) {
        int i = occupants.indexOf(out);
        if (i < 0 || occupants.contains(in)) {
            return false;
        }
        occupants.set(i, in);
        return true;
    }

    void clearOccupants() {
        occupants.clear();
    }

    void restoreOccupants(List<ZoneOccupant> balls) {
        for (ZoneOccupant b : balls) {
            if (!tryEnter(b)) {
                break;
            }
        }
    }
}
