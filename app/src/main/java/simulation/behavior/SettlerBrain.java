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
import simulation.zone.Zone;

/**
 * Vertes et bleues : errer, voir une zone disponible, prévenir les boules de même couleur du champ
 * d'intéraction, la rejoindre et y rester. Les vertes visent génération et régénération, les bleues
 * seulement la génération (et y expulsent une verte si elle est pleine, voir {@link
 * Behaviors#enterZone}).
 */
final class SettlerBrain {
    private SettlerBrain() {}

    static void think(Ball b, Behaviors w) {
        Mind m = b.getMind();
        switch (m.state) {
            case IN_ZONE:
                Zone here = w.act().zones().zoneOf(b);
                if (!Behaviors.accepts(here, b.getFaction())) {
                    // par exemple une verte devenue bleue dans une zone de régénération
                    w.leaveZone(b);
                } else {
                    w.act().wander(b);
                }
                return;
            case JOIN_ZONE:
                w.joinZone(b);
                return;
            default:
                Zone z = w.nearestVisibleAvailableZone(b);
                if (z != null) {
                    w.goJoin(b, z);
                    w.warnAllies(b, ally -> w.goJoin(ally, z));
                    w.joinZone(b);
                } else {
                    w.wander(b);
                }
        }
    }
}
