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
}
