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

/**
 * Ce dont les zones et l'économie ont besoin d'une boule. Les classes de boules (paquet behavior
 * ou simulation) l'implémentent ou l'adaptent.
 */
public interface ZoneOccupant {
    int hp();

    int maxHp();

    BallColor color();

    /** Ajoute des PV, sans dépasser {@link #maxHp()}. */
    void heal(int amount);
}
