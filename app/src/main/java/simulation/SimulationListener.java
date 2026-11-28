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

/** Événements émis par la simulation, appelés sur le thread qui fait avancer la simulation. */
public interface SimulationListener {
    default void onSpawned(Ball ball) {}

    default void onConverted(Ball ball, Faction from) {}

    default void onDied(Ball ball) {}

    /** Une boule en a frappé une autre et lui a retiré {@code dealt} PV. */
    default void onHit(Ball attacker, Ball target, int dealt) {}

    /**
     * Une rouge a frappé le mur de la tuile (tx, ty).
     *
     * @param destroyed true si le mur est tombé sous ce coup
     */
    default void onWallHit(Ball attacker, int tx, int ty, int dealt, boolean destroyed) {}
}
