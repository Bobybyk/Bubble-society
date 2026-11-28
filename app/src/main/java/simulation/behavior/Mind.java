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

import simulation.Ball;

/** État de la machine à états d'une boule. Chaque boule en porte un. */
public final class Mind {
    BallState state = BallState.WANDER;
    /** Boule poursuivie ou fuie. */
    Ball targetBall;
    /** Id de la zone visée (les objets Zone sont recréés quand les murs changent, pas leurs ids). */
    int targetZoneId = -1;
    /** Jaunes : id de la zone d'attache, ou -1 ; point d'attache en coordonnées du monde. */
    int homeZoneId = -1;
    double homeX;
    double homeY;
    boolean hasHome;
    /** Ticks avant le prochain coup. */
    int attackCooldown;

    public BallState state() {
        return state;
    }

    public Ball targetBall() {
        return targetBall;
    }

    public int targetZoneId() {
        return targetZoneId;
    }

    public int homeZoneId() {
        return homeZoneId;
    }

    void clearTargets() {
        targetBall = null;
        targetZoneId = -1;
    }
}
