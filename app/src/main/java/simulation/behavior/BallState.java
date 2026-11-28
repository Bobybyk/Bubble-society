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

/**
 * États de la machine à états des boules. Toutes les couleurs n'utilisent pas tous les états : seules
 * les rouges attaquent les zones et fuient, seules les jaunes rentrent à leur zone d'attache.
 */
public enum BallState {
    /** Errance aléatoire, à la recherche d'une zone ou d'une cible. */
    WANDER,
    /** En route vers une zone vue, ou signalée par une boule de même couleur. */
    JOIN_ZONE,
    /** Admise dans une zone fermée. */
    IN_ZONE,
    /** Poursuite et attaque d'une boule. */
    ATTACK_BALL,
    /** Rouges : attaque des murs d'une zone pour la détruire ou la convertir. */
    ATTACK_ZONE,
    /** Rouges : fuite devant des jaunes trop nombreuses. */
    FLEE,
    /** Jaunes : retour vers leur zone d'attache. */
    RETURN_HOME
}
