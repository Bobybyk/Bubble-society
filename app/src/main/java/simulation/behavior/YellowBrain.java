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
import simulation.Faction;
import simulation.zone.Zone;
import simulation.zone.ZoneType;

/**
 * Jaunes : patrouiller sans trop s'éloigner de leur zone, attaquer les rouges qui s'en approchent
 * (en leur volant des PV), rentrer se soigner dans leur zone jaune quand elles sont faibles.
 */
final class YellowBrain {
    private YellowBrain() {}

    static void think(Ball b, Behaviors w) {
        Mind m = b.getMind();
        if (!m.hasHome) {
            w.setHome(b, w.nearestVisibleZone(b, z -> z.getType() == ZoneType.YELLOW));
        }
        Zone home = w.homeZone(b);
        if (m.state != BallState.IN_ZONE && w.escapeIfEnclosed(b)) {
            // posée au centre de sa zone : elle monte la garde dehors
            return;
        }
        boolean canHeal = home != null && home.getType() == ZoneType.YELLOW;

        if (m.state == BallState.IN_ZONE) {
            // HYPOTHÈSE : une jaune ressort une fois remise, ou dès qu'une rouge approche
            Zone here = w.act().zones().zoneOf(b);
            boolean redNear = b.getHp() > BehaviorConfig.LOW_HP && redNearHome(b, w) != null;
            if (!Behaviors.accepts(here, b.getFaction()) || b.getHp() >= BehaviorConfig.HIGH_HP || redNear) {
                w.leaveZone(b);
            } else {
                w.act().wander(b);
                return;
            }
        }

        if (canHeal && b.getHp() < BehaviorConfig.LOW_HP) {
            m.clearTargets();
            m.state = BallState.RETURN_HOME;
        }

        switch (m.state) {
            case RETURN_HOME:
                if (canHeal
                        && b.getHp() < BehaviorConfig.HIGH_HP
                        && w.distToZone(b, home) <= BehaviorConfig.WALL_REACH
                        && w.enterZone(b, home)) {
                    return;
                }
                if (w.distToHome(b) <= BehaviorConfig.leash() / 2 && b.getHp() >= BehaviorConfig.LOW_HP) {
                    m.state = BallState.WANDER;
                    break;
                }
                w.moveTowardHome(b);
                return;
            case ATTACK_BALL:
                Ball t = m.targetBall;
                if (t != null && w.distToHome(t, m) > BehaviorConfig.leash()) {
                    m.clearTargets();
                    m.state = BallState.RETURN_HOME;
                    w.moveTowardHome(b);
                    return;
                }
                if (w.chase(b)) {
                    return;
                }
                break;
            default:
                break;
        }

        if (w.distToHome(b) > BehaviorConfig.leash()) {
            m.state = BallState.RETURN_HOME;
            w.moveTowardHome(b);
            return;
        }
        Ball red = redNearHome(b, w);
        if (red != null) {
            w.goAttack(b, red);
            w.chase(b);
            return;
        }
        // patrouille : reste près des murs de sa zone
        if (w.distToHome(b) > BehaviorConfig.patrol()) {
            w.moveTowardHome(b);
            return;
        }
        w.wander(b);
    }

    private static Ball redNearHome(Ball b, Behaviors w) {
        for (Ball r : w.visible(b, Faction.RED)) {
            if (r.getWallZone() == null && w.distToHome(r, b.getMind()) <= BehaviorConfig.leash()) {
                return r;
            }
        }
        return null;
    }
}
