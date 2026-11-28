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
 * Réglages des comportements. Chaque valeur marquée HYPOTHÈSE n'est pas fixée par règles.md et est
 * à ajuster en jouant. Distances en tuiles (une tuile = 2 unités du monde), vitesses en unités du
 * monde par seconde, probabilités par seconde.
 */
public final class BehaviorConfig {
    private BehaviorConfig() {}

    public static final double TILE = 2.0;

    // --- Perception ---
    /** HYPOTHÈSE : rayon du champ de vision. */
    public static double VISION_TILES = 8;
    /** HYPOTHÈSE : rayon du « champ d'intéraction » dans lequel une boule prévient les autres. */
    public static double INTERACTION_TILES = 6;
    /** HYPOTHÈSE : distance (unités du monde) pour frapper une boule. Deux boules se touchent à 2. */
    public static double HIT_REACH = 2.6;
    /** HYPOTHÈSE : distance (unités du monde) au mur le plus proche pour entrer ou frapper un mur. */
    public static double WALL_REACH = 3.0;

    // --- Déplacement ---
    /**
     * HYPOTHÈSE : vitesse de trajet vers une zone. L'errance d'origine va en diagonale à environ 2,8.
     */
    public static double SPEED = 3.0;
    /** HYPOTHÈSE : une rouge qui poursuit sprinte, sinon elle ne rattrape jamais une bleue qui erre. */
    public static double CHASE_SPEED = 4.0;
    /** HYPOTHÈSE : une rouge qui fuit. */
    public static double FLEE_SPEED = 3.6;
    /** HYPOTHÈSE : les jaunes chassent plus vite que les rouges ne fuient. */
    public static double YELLOW_CHASE_SPEED = 4.5;

    // --- Combat ---
    /** HYPOTHÈSE : « dégâts proportionnels aux PV » = PV x ce ratio par coup (au moins 1). */
    public static double DAMAGE_RATIO = 0.1;
    /** HYPOTHÈSE : un coup par seconde. */
    public static int ATTACK_COOLDOWN_TICKS = 60;
    /** HYPOTHÈSE : il faut au moins ce nombre de rouges par jaune vue pour attaquer plutôt que fuir. */
    public static int RED_PER_YELLOW_TO_ATTACK = 3;

    // --- Zones ---
    /**
     * HYPOTHÈSE : rouges nécessaires au contact pour convertir une zone de régénération ou détruire
     * une zone jaune = max(2, taille / ce diviseur). Une seule suffit pour une zone de génération.
     * Avec 24, une zone de 72 tuiles demande 3 rouges (il en fallait 9 avec 8, ce qui n'arrivait
     * presque jamais en jeu).
     */
    public static int RED_SIEGE_TILES_PER_ATTACKER = 24;
    /** HYPOTHÈSE : distance (tuiles) à leur zone au-delà de laquelle les jaunes rentrent. */
    public static double YELLOW_LEASH_TILES = 12;
    /**
     * HYPOTHÈSE : sans rouge à chasser, une jaune patrouille à au plus cette distance (tuiles) des
     * murs de sa zone.
     */
    public static double YELLOW_PATROL_TILES = 3;

    // --- Changements de couleur ---
    /** HYPOTHÈSE : sous ce seuil, une verte ou une jaune est « basse ». */
    public static int LOW_HP = 15;
    /** HYPOTHÈSE : au-dessus de ce seuil, une boule est « haute » (PV max 100). */
    public static int HIGH_HP = 70;
    public static double GREEN_TO_RED_CHANCE = 0.05;
    public static double GREEN_TO_BLUE_CHANCE = 0.05;
    /** « cela est rare ». */
    public static double RED_TO_BLUE_CHANCE = 0.005;
    /**
     * HYPOTHÈSE : une bleue dont les PV passent sous sa volonté se convertit (mécanique d'origine) ;
     * elle devient rouge avec cette probabilité, verte sinon.
     */
    public static double BLUE_CONVERSION_RED_SHARE = 0.25;

    // --- Population et fin de partie ---
    /** HYPOTHÈSE : plafond de population au-delà duquel les bleues n'apparaissent plus. */
    public static int POPULATION_CAP = 150;
    /** HYPOTHÈSE : sous ce nombre de vertes, plus d'espoir de les voir redevenir bleues. */
    public static int MIN_GREENS_FOR_HOPE = 3;

    static double vision() {
        return VISION_TILES * TILE;
    }

    static double interaction() {
        return INTERACTION_TILES * TILE;
    }

    static double patrol() {
        return YELLOW_PATROL_TILES * TILE;
    }

    static double leash() {
        return YELLOW_LEASH_TILES * TILE;
    }
}
