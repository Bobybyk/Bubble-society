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
package simulation.behavior;

import java.util.List;
import java.util.Random;
import simulation.Ball;
import simulation.Faction;
import simulation.zone.WallGrid;
import simulation.zone.ZoneManager;

/**
 * Ce que les comportements peuvent lire et faire dans la simulation. Implémenté par
 * {@link simulation.Simulation}, qui garde la main sur les mutations des boules.
 */
public interface Actions {
    Random rng();

    /** Boules vivantes. */
    List<Ball> balls();

    ZoneManager zones();

    WallGrid walls();

    /** Points de construction du joueur. */
    double points();

    boolean isSolid(int tx, int ty);

    /** Errance d'origine du jeu (diagonales et pauses). */
    void wander(Ball b);

    /** Avance d'un tick vers un point, à la vitesse donnée (unités du monde par seconde). */
    void moveToward(Ball b, double x, double y, double speed);

    /** Téléporte une boule (entrée et sortie de zone : les murs sont étanches). */
    void place(Ball b, double x, double y);

    /** @return les PV réellement retirés. */
    int hurt(Ball b, int amount);

    void heal(Ball b, int amount);

    /** Change la couleur d'une boule et prévient la vue. */
    void setFaction(Ball b, Faction f);

    /** Prévient la vue (et le son) d'un coup porté à une boule. */
    default void reportHit(Ball attacker, Ball target, int dealt) {}

    /** Prévient la vue (et le son) d'un coup porté à un mur. */
    default void reportWallHit(Ball attacker, int tx, int ty, int dealt, boolean destroyed) {}
}
