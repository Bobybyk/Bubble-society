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
import simulation.Ball;
import simulation.Faction;
import simulation.zone.Zone;
import simulation.zone.ZoneType;

/**
 * Rouges : fuir ou attaquer les jaunes selon leur nombre, attaquer bleues et vertes pour leur voler
 * des PV, attaquer les zones, se refaire dans une zone de génération rouge, et prévenir les autres
 * rouges de tout ce qu'elles voient.
 */
final class RedBrain {
    private RedBrain() {}

    static void think(Ball b, Behaviors w) {
        Mind m = b.getMind();
        if (m.state == BallState.IN_ZONE) {
            Zone here = w.act().zones().zoneOf(b);
            if (Behaviors.accepts(here, b.getFaction()) && b.getHp() < BehaviorConfig.HIGH_HP) {
                // HYPOTHÈSE : une rouge reste dans sa zone tant qu'elle n'a pas repris des forces
                w.act().wander(b);
                return;
            }
            w.leaveZone(b);
        }

        if (reactToYellows(b, w)) {
            return;
        }

        switch (m.state) {
            case ATTACK_BALL:
                if (w.chase(b)) {
                    return;
                }
                break;
            case ATTACK_ZONE:
                if (w.siege(b)) {
                    return;
                }
                break;
            case JOIN_ZONE:
                w.joinZone(b);
                return;
            default:
                break;
        }

        Ball prey = w.nearestPrey(b, Faction.BLUE, Faction.GREEN);
        Zone target = w.nearestVisibleZone(b, RedBrain::isRedTarget);
        // HYPOTHÈSE : une zone plus proche que la proie la plus proche passe avant elle ; sinon les
        // bleues qui errent autour des zones détournaient les rouges des murs en permanence
        if (target != null && (prey == null || w.distToZone(b, target) < Behaviors.dist(b, prey))) {
            w.goSiege(b, target);
            w.warnAllies(b, ally -> w.goSiege(ally, target));
            w.siege(b);
            return;
        }
        if (prey != null) {
            w.goAttack(b, prey);
            w.warnAllies(b, ally -> w.goAttack(ally, prey));
            w.chase(b);
            return;
        }
        if (b.getHp() < BehaviorConfig.HIGH_HP) {
            Zone home = w.nearestVisibleAvailableZone(b);
            if (home != null) {
                w.goJoin(b, home);
                w.warnAllies(b, ally -> w.goJoin(ally, home));
                w.joinZone(b);
                return;
            }
        }
        w.wander(b);
    }

    /**
     * HYPOTHÈSE : règles.md dit « zones de génération rouge » ; on lit « zones de génération »
     * (celles du joueur).
     */
    static boolean isRedTarget(Zone z) {
        return z.getType() == ZoneType.GENERATION
                || z.getType() == ZoneType.REGENERATION
                || z.getType() == ZoneType.YELLOW;
    }

    /** @return true si la rouge a agi (fuite ou attaque d'une jaune) */
    private static boolean reactToYellows(Ball b, Behaviors w) {
        Mind m = b.getMind();
        List<Ball> yellows = w.visible(b, Faction.YELLOW);
        yellows.removeIf(y -> y.getWallZone() != null);
        if (yellows.isEmpty()) {
            if (m.state == BallState.FLEE) {
                m.clearTargets();
                m.state = BallState.WANDER;
            }
            return false;
        }
        Ball nearest = yellows.get(0);
        int reds = w.visible(b, Faction.RED).size() + 1;
        if (reds >= yellows.size() * BehaviorConfig.RED_PER_YELLOW_TO_ATTACK) {
            if (m.targetBall != nearest || m.state != BallState.ATTACK_BALL) {
                w.goAttack(b, nearest);
                w.warnAllies(b, ally -> w.goAttack(ally, nearest));
            }
            w.chase(b);
        } else {
            m.clearTargets();
            m.state = BallState.FLEE;
            m.targetBall = nearest;
            w.warnAllies(
                    b,
                    ally -> {
                        ally.getMind().clearTargets();
                        ally.getMind().state = BallState.FLEE;
                        ally.getMind().targetBall = nearest;
                    });
            w.flee(b, nearest);
        }
        return true;
    }
}
