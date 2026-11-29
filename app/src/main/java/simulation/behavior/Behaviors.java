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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import simulation.Ball;
import simulation.Faction;
import simulation.zone.Cell;
import simulation.zone.Zone;
import simulation.zone.ZoneOccupant;
import simulation.zone.ZoneType;

/**
 * Machines à états des quatre couleurs (voir règles.md). La simulation appelle {@link #think} pour
 * chaque boule à chaque tick, {@link #perSecond} une fois par seconde et {@link #checkEnd} pour la
 * fin de partie.
 *
 * <p>Perception en O(n²) : suffisant pour quelques centaines de boules.
 */
public final class Behaviors {

    private static final Logger LOG = LoggerFactory.getLogger("society.behavior");
    private final Actions act;

    public Behaviors(Actions act) {
        this.act = act;
    }

    // ------------------------------------------------------------------ boucle

    public void think(Ball b) {
        Mind m = b.getMind();
        BallState before = m.state;
        if (m.attackCooldown > 0) {
            m.attackCooldown--;
        }
        if (m.state == BallState.IN_ZONE && act.zones().zoneOf(b) == null) {
            // zone ouverte ou détruite pendant qu'on y était
            m.state = BallState.WANDER;
        }
        switch (b.getFaction()) {
            case BLUE:
            case GREEN:
                SettlerBrain.think(b, this);
                break;
            case RED:
                RedBrain.think(b, this);
                break;
            case YELLOW:
                YellowBrain.think(b, this);
                break;
            default:
                break;
        }
        if (m.state != before && LOG.isTraceEnabled()) {
            LOG.trace(
                    "#{} ({}) : {} -> {}{}",
                    b.getId(),
                    b.getFaction(),
                    before,
                    m.state,
                    m.targetBall != null
                            ? ", cible #" + m.targetBall.getId()
                            : m.targetZoneId >= 0 ? ", zone " + m.targetZoneId : "");
        }
    }

    /** Changements de couleur aléatoires, une fois par seconde. */
    public void perSecond() {
        for (Ball b : new ArrayList<>(act.balls())) {
            double r = act.rng().nextDouble();
            switch (b.getFaction()) {
                case GREEN:
                    if (b.getHp() < BehaviorConfig.LOW_HP && r < BehaviorConfig.GREEN_TO_RED_CHANCE) {
                        recolor(b, Faction.RED);
                    } else if (b.getHp() > BehaviorConfig.HIGH_HP
                            && r < BehaviorConfig.GREEN_TO_BLUE_CHANCE) {
                        recolor(b, Faction.BLUE);
                    }
                    break;
                case RED:
                    if (b.getHp() > BehaviorConfig.HIGH_HP && r < BehaviorConfig.RED_TO_BLUE_CHANCE) {
                        recolor(b, Faction.BLUE);
                    }
                    break;
                default:
                    break;
            }
        }
    }

    /** Couleur d'arrivée d'une bleue en fin de conversion. */
    public Faction blueConversionTarget() {
        return act.rng().nextDouble() < BehaviorConfig.BLUE_CONVERSION_RED_SHARE
                ? Faction.RED
                : Faction.GREEN;
    }

    /** Appelé par la simulation après tout changement de couleur. */
    public void onRecolored(Ball b) {
        Mind m = b.getMind();
        m.clearTargets();
        if (m.state != BallState.IN_ZONE) {
            m.state = BallState.WANDER;
        }
    }

    private void recolor(Ball b, Faction f) {
        act.setFaction(b, f);
    }

    /**
     * HYPOTHÈSE : la partie s'arrête quand il n'y a plus de bleue, que les vertes sont trop peu
     * nombreuses pour redevenir bleues, et que les bleues ne peuvent plus revenir (plafond atteint,
     * ou plus de zone de génération et plus de points).
     *
     * @return null si la partie continue
     */
    public GameOutcome checkEnd(long tick) {
        int blues = 0;
        int greens = 0;
        for (Ball b : act.balls()) {
            if (b.getFaction() == Faction.BLUE) {
                blues++;
            } else if (b.getFaction() == Faction.GREEN) {
                greens++;
            }
        }
        if (blues > 0 || greens >= BehaviorConfig.MIN_GREENS_FOR_HOPE) {
            return null;
        }
        List<GameOutcome.Cause> causes = new ArrayList<>();
        boolean noGeneration =
                act.zones().zones().stream().noneMatch(z -> z.getType() == ZoneType.GENERATION);
        if (noGeneration && act.points() <= 0) {
            causes.add(GameOutcome.Cause.REDS_CONTROL_GENERATION);
        }
        if (act.balls().size() >= BehaviorConfig.POPULATION_CAP) {
            causes.add(GameOutcome.Cause.POPULATION_CAP_REACHED);
        }
        if (causes.isEmpty()) {
            return null;
        }
        causes.add(GameOutcome.Cause.TOO_FEW_GREENS);
        return new GameOutcome(tick, causes);
    }

    /** Rattache une jaune à une zone (ou au point où elle est posée si zone est null). */
    public void setHome(Ball yellow, Zone zone) {
        Mind m = yellow.getMind();
        m.hasHome = true;
        if (zone != null) {
            m.homeZoneId = zone.id();
            m.homeX = worldX(zone.centerX());
            m.homeY = worldY(zone.centerY());
        } else {
            m.homeZoneId = -1;
            m.homeX = yellow.getX();
            m.homeY = yellow.getY();
        }
    }

    // ------------------------------------------------------------------ coordonnées

    static int tileX(double x) {
        return (int) Math.floor(x / BehaviorConfig.TILE + 0.5);
    }

    static int tileY(double y) {
        return (int) Math.floor(-y / BehaviorConfig.TILE + 0.5);
    }

    static double worldX(double tx) {
        return tx * BehaviorConfig.TILE;
    }

    static double worldY(double ty) {
        return -ty * BehaviorConfig.TILE;
    }

    static double dist(Ball a, Ball b) {
        return Math.hypot(a.getX() - b.getX(), a.getY() - b.getY());
    }

    // ------------------------------------------------------------------ zones

    Actions act() {
        return act;
    }

    Zone zoneById(int id) {
        if (id < 0) {
            return null;
        }
        for (Zone z : act.zones().zones()) {
            if (z.id() == id) {
                return z;
            }
        }
        return null;
    }

    /** Distance (monde) de la boule au mur le plus proche de la zone, 0 si elle est dedans. */
    double distToZone(Ball b, Zone z) {
        if (z.contains(tileX(b.getX()), tileY(b.getY()))) {
            return 0;
        }
        long c = nearestWall(b, z);
        return c == Long.MIN_VALUE ? Double.MAX_VALUE : distToCell(b, c);
    }

    private static double distToCell(Ball b, long c) {
        return Math.hypot(worldX(Cell.x(c)) - b.getX(), worldY(Cell.y(c)) - b.getY());
    }

    long nearestWall(Ball b, Zone z) {
        long best = Long.MIN_VALUE;
        double bestD = Double.MAX_VALUE;
        for (long c : z.borderCells()) {
            if (act.walls().hp(Cell.x(c), Cell.y(c)) <= 0) {
                continue;
            }
            double d = distToCell(b, c);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /** Quelles couleurs une zone accueille. */
    static boolean accepts(Zone z, Faction f) {
        if (z == null) {
            return false;
        }
        switch (f) {
            case GREEN:
                return z.getType() == ZoneType.GENERATION || z.getType() == ZoneType.REGENERATION;
            case BLUE:
                return z.getType() == ZoneType.GENERATION;
            case RED:
                return z.getType() == ZoneType.RED_GENERATION;
            case YELLOW:
                return z.getType() == ZoneType.YELLOW;
            default:
                return false;
        }
    }

    /** Disponible : il reste de la place, ou c'est une bleue et il y a une verte à expulser. */
    boolean isAvailable(Zone z, Ball b) {
        if (!accepts(z, b.getFaction())) {
            return false;
        }
        if (!z.isFull()) {
            return true;
        }
        return b.getFaction() == Faction.BLUE && weakestGreen(z) != null;
    }

    private static Ball weakestGreen(Zone z) {
        Ball best = null;
        for (ZoneOccupant o : z.occupants()) {
            if (o instanceof Ball && ((Ball) o).getFaction() == Faction.GREEN) {
                Ball g = (Ball) o;
                if (best == null || g.getHp() < best.getHp()) {
                    best = g;
                }
            }
        }
        return best;
    }

    Zone nearestVisibleZone(Ball b, Predicate<Zone> filter) {
        Zone best = null;
        double bestD = BehaviorConfig.vision();
        for (Zone z : act.zones().zones()) {
            double d = distToZone(b, z);
            if (d <= bestD && filter.test(z)) {
                best = z;
                bestD = d;
            }
        }
        return best;
    }

    Zone nearestVisibleAvailableZone(Ball b) {
        return nearestVisibleZone(b, z -> isAvailable(z, b));
    }

    /**
     * Entre dans la zone. HYPOTHÈSE : les murs sont étanches, une boule arrivée contre un mur est
     * placée à l'intérieur s'il reste de la place (pas de porte modélisée). Une bleue expulse la verte
     * la plus faible si la zone est pleine.
     */
    boolean enterZone(Ball b, Zone z) {
        Mind m = b.getMind();
        if (!accepts(z, b.getFaction())) {
            return false;
        }
        if (!z.tryEnter(b)) {
            Ball victim = b.getFaction() == Faction.BLUE ? weakestGreen(z) : null;
            if (victim == null || !z.replace(victim, b)) {
                m.clearTargets();
                m.state = BallState.WANDER;
                return false;
            }
            putOutside(victim, z);
        }
        List<Long> cells = new ArrayList<>(z.interiorCells());
        long c = cells.get(act.rng().nextInt(cells.size()));
        act.place(b, worldX(Cell.x(c)), worldY(Cell.y(c)));
        m.clearTargets();
        m.state = BallState.IN_ZONE;
        return true;
    }

    /**
     * Une boule posée à l'intérieur d'une zone sans y avoir été admise (une jaune achetée par le
     * joueur, posée au centre de sa zone) serait enfermée par les murs : on la sort par-dessus le mur
     * le plus proche.
     *
     * @return true si la boule a été sortie
     */
    boolean escapeIfEnclosed(Ball b) {
        Zone z = act.zones().zoneAt(tileX(b.getX()), tileY(b.getY()));
        if (z == null || act.zones().zoneOf(b) == z) {
            return false;
        }
        putOutside(b, z);
        return true;
    }

    /** Sort de la zone par-dessus le mur le plus proche. */
    void leaveZone(Ball b) {
        Zone z = act.zones().zoneOf(b);
        if (z != null) {
            putOutside(b, z);
        }
        b.getMind().state = BallState.WANDER;
    }

    private void putOutside(Ball b, Zone z) {
        z.leave(b);
        b.getMind().state = BallState.WANDER;
        b.getMind().clearTargets();
        long wall = nearestWall(b, z);
        if (wall == Long.MIN_VALUE) {
            return;
        }
        int wx = Cell.x(wall);
        int wy = Cell.y(wall);
        double dx = wx - z.centerX();
        double dy = wy - z.centerY();
        double len = Math.max(1e-6, Math.hypot(dx, dy));
        for (int k = 1; k <= 4; k++) {
            int tx = (int) Math.round(wx + dx / len * k);
            int ty = (int) Math.round(wy + dy / len * k);
            if (!act.isSolid(tx, ty) && act.zones().zoneAt(tx, ty) == null && tx >= 0 && ty >= 0) {
                act.place(b, worldX(tx), worldY(ty));
                return;
            }
        }
        // repli : n'importe quelle case libre autour du mur
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = -1; oy <= 1; oy++) {
                int tx = wx + ox;
                int ty = wy + oy;
                if (!act.isSolid(tx, ty) && act.zones().zoneAt(tx, ty) == null && tx >= 0 && ty >= 0) {
                    act.place(b, worldX(tx), worldY(ty));
                    return;
                }
            }
        }
    }

    /** Nombre de rouges nécessaires au contact pour s'en prendre aux murs d'une zone. */
    static int siegeRequirement(Zone z) {
        if (z.getType() == ZoneType.GENERATION) {
            return 1;
        }
        return Math.max(2, z.size() / BehaviorConfig.RED_SIEGE_TILES_PER_ATTACKER);
    }

    // ------------------------------------------------------------------ perception

    List<Ball> visible(Ball b, Faction f) {
        List<Ball> out = new ArrayList<>();
        double r = BehaviorConfig.vision();
        for (Ball o : act.balls()) {
            if (o != b && o.getFaction() == f && dist(b, o) <= r) {
                out.add(o);
            }
        }
        out.sort(Comparator.comparingDouble(o -> dist(b, o)));
        return out;
    }

    /** Proie visible la plus proche hors zone (une boule à l'abri derrière les murs est intouchable). */
    Ball nearestPrey(Ball b, Faction... colors) {
        Ball best = null;
        double bestD = BehaviorConfig.vision();
        for (Ball o : act.balls()) {
            if (o == b || o.getWallZone() != null) {
                continue;
            }
            boolean match = false;
            for (Faction f : colors) {
                match |= o.getFaction() == f;
            }
            double d = dist(b, o);
            if (match && d <= bestD) {
                best = o;
                bestD = d;
            }
        }
        return best;
    }

    /** Prévient les boules de même couleur du champ d'intéraction qui errent encore. */
    void warnAllies(Ball b, Consumer<Ball> action) {
        double r = BehaviorConfig.interaction();
        for (Ball o : act.balls()) {
            if (o != b
                    && o.getFaction() == b.getFaction()
                    && o.getMind().state == BallState.WANDER
                    && dist(b, o) <= r) {
                action.accept(o);
            }
        }
    }

    // ------------------------------------------------------------------ actions

    void goJoin(Ball b, Zone z) {
        Mind m = b.getMind();
        m.clearTargets();
        m.state = BallState.JOIN_ZONE;
        m.targetZoneId = z.id();
    }

    void goAttack(Ball b, Ball target) {
        Mind m = b.getMind();
        m.clearTargets();
        m.state = BallState.ATTACK_BALL;
        m.targetBall = target;
    }

    void goSiege(Ball b, Zone z) {
        Mind m = b.getMind();
        m.clearTargets();
        m.state = BallState.ATTACK_ZONE;
        m.targetZoneId = z.id();
    }

    void wander(Ball b) {
        b.getMind().state = BallState.WANDER;
        act.wander(b);
    }

    /** Avance vers la zone visée et y entre ; repart en errance si elle n'est plus disponible. */
    void joinZone(Ball b) {
        Mind m = b.getMind();
        Zone z = zoneById(m.targetZoneId);
        if (z == null || !isAvailable(z, b)) {
            m.clearTargets();
            wander(b);
            return;
        }
        if (distToZone(b, z) <= BehaviorConfig.WALL_REACH) {
            enterZone(b, z);
            return;
        }
        act.moveToward(b, worldX(z.centerX()), worldY(z.centerY()), BehaviorConfig.SPEED);
    }

    /**
     * Poursuit la boule visée et la frappe au contact. Rouge contre bleue ou verte, et jaune contre
     * rouge : l'attaquante gagne les PV retirés.
     *
     * @return false si la cible est perdue (morte, à l'abri dans une zone ou hors de vue)
     */
    boolean chase(Ball b) {
        Mind m = b.getMind();
        Ball t = m.targetBall;
        if (t == null
                || !t.isAlive()
                || t.getWallZone() != null
                || dist(b, t) > BehaviorConfig.vision() * 1.5
                || !isEnemy(b, t)) {
            m.clearTargets();
            m.state = BallState.WANDER;
            return false;
        }
        if (dist(b, t) > BehaviorConfig.HIT_REACH) {
            double speed =
                    b.getFaction() == Faction.YELLOW
                            ? BehaviorConfig.YELLOW_CHASE_SPEED
                            : BehaviorConfig.CHASE_SPEED;
            act.moveToward(b, t.getX(), t.getY(), speed);
            return true;
        }
        if (m.attackCooldown <= 0) {
            int dealt = act.hurt(t, damage(b));
            m.attackCooldown = BehaviorConfig.ATTACK_COOLDOWN_TICKS;
            act.reportHit(b, t, dealt);
            boolean steals =
                    (b.getFaction() == Faction.RED && t.getFaction() != Faction.YELLOW)
                            || (b.getFaction() == Faction.YELLOW && t.getFaction() == Faction.RED);
            if (steals) {
                act.heal(b, dealt);
            }
        }
        return true;
    }

    static int damage(Ball b) {
        return Math.max(1, (int) Math.round(b.getHp() * BehaviorConfig.DAMAGE_RATIO));
    }

    private static boolean isEnemy(Ball b, Ball t) {
        if (b.getFaction() == Faction.RED) {
            return t.getFaction() != Faction.RED;
        }
        if (b.getFaction() == Faction.YELLOW) {
            return t.getFaction() == Faction.RED;
        }
        return false;
    }

    void flee(Ball b, Ball from) {
        double dx = b.getX() - from.getX();
        double dy = b.getY() - from.getY();
        double d = Math.max(1e-6, Math.hypot(dx, dy));
        act.moveToward(
                b,
                b.getX() + dx / d * 10,
                b.getY() + dy / d * 10,
                BehaviorConfig.FLEE_SPEED);
    }

    /**
     * Rouges : attaque du mur le plus proche d'une zone. Il faut assez de rouges au contact ; chaque
     * coup coûte à la rouge autant de PV qu'il en retire au mur. Une zone de régénération dont un
     * mur allait tomber devient une zone de génération rouge (le mur reste debout à 1 PV) ; les
     * autres zones s'ouvrent quand un mur tombe.
     *
     * @return false si la zone n'est plus une cible
     */
    boolean siege(Ball b) {
        Mind m = b.getMind();
        Zone z = zoneById(m.targetZoneId);
        if (z == null || !RedBrain.isRedTarget(z)) {
            if (z != null && b.getHp() < BehaviorConfig.HIGH_HP && isAvailable(z, b)) {
                goJoin(b, z);
                return true;
            }
            m.clearTargets();
            m.state = BallState.WANDER;
            return false;
        }
        long wall = nearestWall(b, z);
        if (wall == Long.MIN_VALUE) {
            m.clearTargets();
            m.state = BallState.WANDER;
            return false;
        }
        double wx = worldX(Cell.x(wall));
        double wy = worldY(Cell.y(wall));
        if (Math.hypot(wx - b.getX(), wy - b.getY()) > BehaviorConfig.WALL_REACH) {
            act.moveToward(b, wx, wy, BehaviorConfig.SPEED);
            return true;
        }
        int attackers = 0;
        for (Ball o : act.balls()) {
            if (o.getFaction() == Faction.RED
                    && o.getMind().state == BallState.ATTACK_ZONE
                    && o.getMind().targetZoneId == z.id()
                    && distToZone(o, z) <= BehaviorConfig.WALL_REACH) {
                attackers++;
            }
        }
        if (attackers < siegeRequirement(z)) {
            // en attendant les renforts, on appelle les rouges proches
            warnAllies(b, ally -> goSiege(ally, z));
            return true;
        }
        if (m.attackCooldown > 0) {
            return true;
        }
        m.attackCooldown = BehaviorConfig.ATTACK_COOLDOWN_TICKS;
        int tx = Cell.x(wall);
        int ty = Cell.y(wall);
        int wallHp = act.walls().hp(tx, ty);
        int dmg = damage(b);
        if (z.getType() == ZoneType.REGENERATION && dmg >= wallHp) {
            int dealt = act.walls().damage(tx, ty, wallHp - 1);
            act.hurt(b, dealt);
            act.reportWallHit(b, tx, ty, dealt, false);
            convertToRed(z);
            return true;
        }
        int dealt = act.walls().damage(tx, ty, dmg);
        act.hurt(b, dealt);
        act.reportWallHit(b, tx, ty, dealt, !act.walls().isWall(tx, ty));
        return true;
    }

    private void convertToRed(Zone z) {
        LOG.info("Zone {} prise par les rouges : elle devient une zone de génération rouge", z.id());
        z.setType(ZoneType.RED_GENERATION);
        for (ZoneOccupant o : new ArrayList<>(z.occupants())) {
            if (o instanceof Ball && ((Ball) o).getFaction() != Faction.RED) {
                putOutside((Ball) o, z);
            }
        }
    }

    // ------------------------------------------------------------------ jaunes

    double distToHome(Ball b) {
        return distToHome(b, b.getMind());
    }

    /** Distance de la boule o au point d'attache décrit par la mémoire home. */
    double distToHome(Ball o, Mind home) {
        Zone z = zoneById(home.homeZoneId);
        if (z != null) {
            return distToZone(o, z);
        }
        return Math.hypot(o.getX() - home.homeX, o.getY() - home.homeY);
    }

    Zone homeZone(Ball b) {
        return zoneById(b.getMind().homeZoneId);
    }

    void moveTowardHome(Ball b) {
        Mind m = b.getMind();
        act.moveToward(b, m.homeX, m.homeY, BehaviorConfig.SPEED);
    }
}
