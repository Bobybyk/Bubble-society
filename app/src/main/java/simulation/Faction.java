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

/** Couleur d'une boule. Bleu = follower, rouge = insurgent, vert = malade, jaune = défenseur. */
public enum Faction {
    BLUE,
    RED,
    GREEN,
    YELLOW;

    /**
     * La faction vers laquelle la commande de conversion forcée fait passer une boule : bleu et
     * rouge s'échangent, une verte guérit, une jaune ne change pas.
     */
    public Faction opposite() {
        switch (this) {
            case BLUE:
                return RED;
            case RED:
            case GREEN:
                return BLUE;
            default:
                return YELLOW;
        }
    }
}
