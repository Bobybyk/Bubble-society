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

/** Fin de partie : plus aucune boule bleue et aucun moyen d'en voir revenir. */
public final class GameOutcome {
    public enum Cause {
        /** Plus aucune zone de génération et plus de points pour en construire. */
        REDS_CONTROL_GENERATION,
        /** La population a atteint le plafond : les bleues n'apparaissent plus. */
        POPULATION_CAP_REACHED,
        /** Trop peu de vertes pour espérer redevenir bleues. */
        TOO_FEW_GREENS
    }

    private final long tick;
    private final List<Cause> causes;

    public GameOutcome(long tick, List<Cause> causes) {
        this.tick = tick;
        this.causes = List.copyOf(causes);
    }

    public long tick() {
        return tick;
    }

    public List<Cause> causes() {
        return causes;
    }

    @Override
    public String toString() {
        return "Fin de partie au tick " + tick + " : " + causes;
    }
}
