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

/** Types de zone (voir règles.md, section « Les zones »). */
public enum ZoneType {
    /** Régénère les PV des boules présentes, ne produit rien. */
    REGENERATION,
    /** Régénère les PV et produit des points pour le joueur. */
    GENERATION,
    /** Régénère uniquement les PV des boules jaunes. */
    YELLOW,
    /**
     * Zone de génération prise par les rouges (conversion d'une zone de régénération).
     *
     * <p>HYPOTHÈSE : elle soigne les rouges mais ne rapporte ni ne coûte rien au joueur. Le joueur
     * ne peut pas assigner ce type lui-même.
     */
    RED_GENERATION
}
