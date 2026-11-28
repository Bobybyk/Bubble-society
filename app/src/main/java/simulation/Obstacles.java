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
package simulation;

/**
 * Grille de tuiles solides vue par la simulation. La tuile (tx, ty) a son centre en (tx * 2, -ty *
 * 2) dans les coordonnées du monde, et une demi-taille de 1.
 */
public interface Obstacles {
    /** Aucun obstacle. */
    Obstacles NONE = (tx, ty) -> false;

    /**
     * @return true si la tuile est solide. Doit renvoyer false hors de la carte.
     */
    boolean isSolid(int tx, int ty);
}
