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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import simulation.behavior.Actions;
import simulation.behavior.BehaviorConfig;
import simulation.behavior.Behaviors;
import simulation.behavior.GameOutcome;
import simulation.economy.Economy;
import simulation.zone.WallGrid;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;

/**
 * Cœur du jeu, en Java pur : boules, PV, zones, conversions, apparitions et collisions. Avance par
 * pas de temps fixe ({@link #TICK}) ; aucune dépendance à OpenGL ni à l'horloge système, donc
 * entièrement testable et rejouable avec une graine.
 *
 * <p>Toutes les méthodes doivent être appelées depuis un seul thread (celui du moteur), sauf les
 * réglages volatils {@link #setWandering} et {@link #setAutoSpawn}.
 */
public final class Simulation {

    private static final Logger LOG = LoggerFactory.getLogger("society.simulation");
    private static final Logger HITS = LoggerFactory.getLogger("society.behavior");
    /** bilan de la population en DEBUG toutes les 10 secondes de jeu */
    private static final int SUMMARY_PERIOD = 10 * 60;

    public static final int TICKS_PER_SECOND = 60;
    public static final double TICK = 1.0 / TICKS_PER_SECOND;

    /** une boule hors zone perd 1 PV toutes les secondes */
    public static final int HP_DECAY_PERIOD = TICKS_PER_SECOND;
    /** de nouvelles boules bleues apparaissent toutes les 2 secondes */
    public static final int SPAWN_PERIOD = 2 * TICKS_PER_SECOND;
    /** durée d'une conversion bleu vers rouge */
    public static final int CONVERSION_TICKS = 2 * TICKS_PER_SECOND;
    /** au-delà, advance() abandonne le retard pour ne pas geler le jeu */
    public static final int MAX_STEPS_PER_ADVANCE = 10;

    public static final double WANDER_SPEED = 2.0;
    public static final int SHIFTING_MIN = 150;
    public static final int SHIFTING_MAX = 300;
    public static final int COOLDOWN_MIN = 150;
    public static final int COOLDOWN_MAX = 300;

    public static final double DEFAULT_SPAWN_X = 120;
    public static final double DEFAULT_SPAWN_Y = -120;

    private final Random rng;
    private final List<Ball> balls = new ArrayList<>();
    private final List<Ball> ballsView = Collections.unmodifiableList(balls);
    private final List<RectZone> zones = new ArrayList<>();
    private final List<SimulationListener> listeners = new ArrayList<>();
    private Obstacles obstacles = Obstacles.NONE;
    private final WallGrid walls = new WallGrid();
    private final ZoneManager zoneManager = new ZoneManager(walls);
    private final Economy economy = new Economy(zoneManager);
    private final Behaviors behaviors = new Behaviors(new Control());
    private GameOutcome outcome;

    private long tick = 0;
    private double accumulator = 0;
    private int nextId = 0;
    private double spawnX = DEFAULT_SPAWN_X;
    private double spawnY = DEFAULT_SPAWN_Y;

    private volatile boolean wandering = true;
    private volatile boolean autoSpawn = true;

    public Simulation() {
        this(new Random());
    }

    public Simulation(long seed) {
        this(new Random(seed));
    }

    public Simulation(Random rng) {
        this.rng = rng;
    }

    // ------------------------------------------------------------------ boucle

    /**
     * Fait avancer la simulation d'une durée réelle : exécute autant de pas fixes que nécessaire et
     * garde le reste pour l'appel suivant.
     *
     * @return le nombre de pas exécutés
     */
    public int advance(double realSeconds) {
        accumulator += Math.max(0, realSeconds);
        int steps = 0;
        while (accumulator >= TICK) {
            if (steps == MAX_STEPS_PER_ADVANCE) {
                LOG.warn(
                        "Simulation en retard de {} ms : le temps de jeu ralentit",
                        Math.round(accumulator * 1000));
                accumulator = 0;
                break;
            }
            step();
            accumulator -= TICK;
            steps++;
        }
        return steps;
    }

    /** Un pas de simulation de durée {@link #TICK}. */
    public void step() {
        tick++;

        boolean wanderNow = wandering;
        if (wanderNow) {
            // les comportements peuvent tuer ou recolorer : on parcourt une copie
            for (Ball b : new ArrayList<>(balls)) {
                if (b.isAlive()) {
                    behaviors.think(b);
                }
            }
            killExhausted();
        } else {
            for (Ball b : balls) {
                b.moveTo(b.x, b.y);
            }
        }

        resolveCollisions();
        clampToMap();
        updateZones();
        economy.advance(TICK);
        updateConversions();

        if (tick % HP_DECAY_PERIOD == 0) {
            decayHp();
            behaviors.perSecond();
            if (outcome == null) {
                outcome = behaviors.checkEnd(tick);
                if (outcome != null) {
                    LOG.info("Fin de partie : {}", outcome);
                }
            }
        }
        if (autoSpawn && tick % SPAWN_PERIOD == 0) {
            multiSpawn();
        }
        if (tick % SUMMARY_PERIOD == 0 && LOG.isDebugEnabled()) {
            LOG.debug(
                    "{} s : {} bleues, {} vertes, {} rouges, {} jaunes, {} zones, {} points",
                    tick / TICKS_PER_SECOND,
                    countAlive(Faction.BLUE),
                    countAlive(Faction.GREEN),
                    countAlive(Faction.RED),
                    countAlive(Faction.YELLOW),
                    zoneManager.zones().size(),
                    Math.round(economy.points()));
        }
    }

    // ------------------------------------------------------------------ apparition

    public Ball spawn(Faction faction, double x, double y, int hp, int will, double radius) {
        Ball b = new Ball(nextId++, faction, hp, will, radius, x, y);
        balls.add(b);
        b.setZoneId(zoneAt(x, y));
        LOG.debug("Apparition {}", b);
        for (SimulationListener l : listeners) {
            l.onSpawned(b);
        }
        return b;
    }

    /** Boule aux statistiques aléatoires : PV dans [25 ; 50], volonté dans [5 ; PV]. */
    public Ball spawnRandom(Faction faction, double x, double y) {
        int hp = rng.nextInt(26) + 25;
        int will = Math.min(rng.nextInt(hp) + 5, hp);
        double radius = rng.nextInt(10) + 1;
        return spawn(faction, x, y, hp, will, radius);
    }

    public Ball spawnRandom(Faction faction) {
        return spawnRandom(faction, spawnX, spawnY);
    }

    /**
     * Fait apparaître 1 à 5 boules bleues au point d'apparition, sans dépasser le plafond de
     * population ({@link BehaviorConfig#POPULATION_CAP}).
     */
    public int multiSpawn() {
        int n = Math.min(rng.nextInt(5) + 1, BehaviorConfig.POPULATION_CAP - balls.size());
        for (int i = 0; i < n; i++) {
            spawnRandom(Faction.BLUE);
        }
        return n;
    }

    // ------------------------------------------------------------------ règles

    private void wander(Ball b) {
        if (b.wanderTicksLeft <= 0 && b.vx == 0) {
            // nouvelle direction diagonale
            b.vx = rng.nextBoolean() ? WANDER_SPEED : -WANDER_SPEED;
            b.vy = rng.nextBoolean() ? WANDER_SPEED : -WANDER_SPEED;
            b.wanderTicksLeft = SHIFTING_MIN + rng.nextInt(SHIFTING_MAX - SHIFTING_MIN + 1);
        } else if (b.wanderTicksLeft > 0) {
            b.wanderTicksLeft--;
            if (b.wanderTicksLeft == 0 && b.vx != 0) {
                // pause avant la prochaine direction
                b.vx = 0;
                b.vy = 0;
                b.wanderTicksLeft = COOLDOWN_MIN + rng.nextInt(COOLDOWN_MAX - COOLDOWN_MIN + 1);
            }
        }
        b.moveTo(b.x + b.vx * TICK, b.y + b.vy * TICK);
    }

    /** La carte s'étend vers la droite et vers le bas uniquement : x >= 0 et y <= 0. */
    private void clampToMap() {
        for (Ball b : balls) {
            b.x = Math.max(0, b.x);
            b.y = Math.min(0, b.y);
        }
    }

    private void updateZones() {
        zoneManager.refresh();
        for (Ball b : balls) {
            b.setZoneId(zoneAt(b.x, b.y));
            updateWallZone(b);
        }
    }

    /**
     * Fait entrer ou sortir une boule des zones fermées par des murs, selon la tuile sous son
     * centre.
     *
     * <p>HYPOTHÈSE : une boule qui arrive dans une zone pleine n'y est pas admise : elle continue de
     * perdre des PV comme dehors.
     */
    private void updateWallZone(Ball b) {
        int tx = (int) Math.floor(b.x / 2 + 0.5);
        int ty = (int) Math.floor(-b.y / 2 + 0.5);
        Zone here = zoneManager.zoneAt(tx, ty);
        Zone current = zoneManager.zoneOf(b);
        if (here != current && current != null) {
            current.leave(b);
            current = null;
        }
        if (here != null && current == null && here.tryEnter(b)) {
            current = here;
        }
        b.setWallZone(current);
    }

    private void updateConversions() {
        for (Ball b : balls) {
            if (b.getFaction() == Faction.BLUE && !b.isConverting() && b.getHp() < b.getWill()) {
                b.startConversion(CONVERSION_TICKS);
            }
            if (b.tickConversion()) {
                Faction from = b.getFaction();
                Faction to = from == Faction.BLUE ? behaviors.blueConversionTarget() : from.opposite();
                recolor(b, to);
            }
        }
    }

    private void decayHp() {
        List<Ball> died = new ArrayList<>();
        // les jaunes perdent deux fois moins de PV hors zone : une seconde sur deux
        boolean yellowsDecay = (tick / HP_DECAY_PERIOD) % 2 == 0;
        for (Ball b : balls) {
            if (!b.isInZone() && (b.getFaction() != Faction.YELLOW || yellowsDecay)) {
                b.decreaseHp();
            }
            if (b.getHp() < 1) {
                died.add(b);
            }
        }
        for (Ball b : died) {
            kill(b);
        }
    }

    /** Tue une boule vivante et la retire de la simulation. */
    public void kill(Ball b) {
        if (!b.isAlive()) {
            return;
        }
        b.kill();
        balls.remove(b);
        LOG.debug("Mort {}", b);
        for (SimulationListener l : listeners) {
            l.onDied(b);
        }
    }

    /** Force la conversion immédiate d'une boule vers l'autre faction. */
    public void convert(Ball b) {
        if (!b.isAlive()) {
            return;
        }
        recolor(b, b.getFaction().opposite());
    }

    private void recolor(Ball b, Faction to) {
        Faction from = b.getFaction();
        if (from == to) {
            return;
        }
        b.convertTo(to);
        LOG.debug("Conversion {} -> {} : {}", from, to, b);
        behaviors.onRecolored(b);
        for (SimulationListener l : listeners) {
            l.onConverted(b, from);
        }
    }

    /** Retire les boules tombées à 0 PV pendant les combats. */
    private void killExhausted() {
        List<Ball> died = new ArrayList<>();
        for (Ball b : balls) {
            if (b.getHp() < 1) {
                died.add(b);
            }
        }
        for (Ball b : died) {
            kill(b);
        }
    }

    /**
     * Pose une boule jaune rattachée à une zone (de préférence une zone jaune, où elle se soigne).
     * Ne débite pas de points : l'achat reste à brancher sur l'économie.
     */
    public Ball spawnYellow(Zone home, int hp) {
        return spawnYellow(home, hp, home.centerX(), home.centerY());
    }

    /**
     * Pose une boule jaune rattachée à une zone, sur la tuile (tx, ty) où le joueur a cliqué. Elle
     * sort ensuite de la zone par le mur le plus proche de ce point.
     */
    public Ball spawnYellow(Zone home, int hp, double tx, double ty) {
        double x = tx * 2;
        double y = -ty * 2;
        Ball b = spawn(Faction.YELLOW, x, y, hp, 0, 1);
        behaviors.setHome(b, home);
        return b;
    }

    /** Fin de partie, ou null tant qu'elle continue. */
    public GameOutcome getOutcome() {
        return outcome;
    }

    /** Ce que les comportements ont le droit de faire. */
    private final class Control implements Actions {
        @Override
        public Random rng() {
            return rng;
        }

        @Override
        public List<Ball> balls() {
            return ballsView;
        }

        @Override
        public ZoneManager zones() {
            return zoneManager;
        }

        @Override
        public WallGrid walls() {
            return walls;
        }

        @Override
        public double points() {
            return economy.points();
        }

        @Override
        public boolean isSolid(int tx, int ty) {
            return Simulation.this.isSolid(tx, ty);
        }

        @Override
        public void wander(Ball b) {
            Simulation.this.wander(b);
        }

        @Override
        public void moveToward(Ball b, double tx, double ty, double speed) {
            double dx = tx - b.x;
            double dy = ty - b.y;
            double d = Math.hypot(dx, dy);
            if (d < 1e-9) {
                b.moveTo(b.x, b.y);
                return;
            }
            double step = Math.min(d, speed * TICK);
            b.moveTo(b.x + dx / d * step, b.y + dy / d * step);
        }

        @Override
        public void place(Ball b, double x, double y) {
            b.moveTo(x, y);
        }

        @Override
        public int hurt(Ball b, int amount) {
            return b.hurt(amount);
        }

        @Override
        public void heal(Ball b, int amount) {
            b.heal(amount);
        }

        @Override
        public void setFaction(Ball b, Faction f) {
            recolor(b, f);
        }

        @Override
        public void reportHit(Ball attacker, Ball target, int dealt) {
            HITS.trace("#{} frappe #{} : -{} PV", attacker.getId(), target.getId(), dealt);
            for (SimulationListener l : listeners) {
                l.onHit(attacker, target, dealt);
            }
        }

        @Override
        public void reportWallHit(Ball attacker, int tx, int ty, int dealt, boolean destroyed) {
            if (destroyed) {
                LOG.debug("Mur ({}, {}) abattu par #{}", tx, ty, attacker.getId());
            } else {
                HITS.trace("#{} frappe le mur ({}, {}) : -{} PV", attacker.getId(), tx, ty, dealt);
            }
            for (SimulationListener l : listeners) {
                l.onWallHit(attacker, tx, ty, dealt, destroyed);
            }
        }
    }

    // ------------------------------------------------------------------ collisions

    private void resolveCollisions() {
        for (Ball b : balls) {
            collideWithTiles(b);
        }
        for (int i = 0; i < balls.size(); i++) {
            for (int j = i + 1; j < balls.size(); j++) {
                collideBalls(balls.get(i), balls.get(j));
            }
        }
        for (Ball b : balls) {
            collideWithTiles(b);
        }
    }

    /** Repousse la boule hors de la tuile solide la plus proche (deux passes). */
    private void collideWithTiles(Ball b) {
        for (int pass = 0; pass < 2; pass++) {
            int cx = (int) Math.floor(b.x / 2 + 0.5);
            int cy = (int) Math.floor(-b.y / 2 + 0.5);
            double bestDist = Double.MAX_VALUE;
            double bestX = 0;
            double bestY = 0;
            boolean found = false;
            for (int tx = cx - 2; tx <= cx + 2; tx++) {
                for (int ty = cy - 2; ty <= cy + 2; ty++) {
                    if (!isSolid(tx, ty)) {
                        continue;
                    }
                    double tcx = tx * 2.0;
                    double tcy = -ty * 2.0;
                    double d = (tcx - b.x) * (tcx - b.x) + (tcy - b.y) * (tcy - b.y);
                    if (d < bestDist) {
                        bestDist = d;
                        bestX = tcx;
                        bestY = tcy;
                        found = true;
                    }
                }
            }
            if (!found) {
                return;
            }
            double dx = bestX - b.x;
            double dy = bestY - b.y;
            double px = Math.abs(dx) - (Ball.HALF_EXTENT + 1.0);
            double py = Math.abs(dy) - (Ball.HALF_EXTENT + 1.0);
            if (px < 0 && py < 0) {
                if (px > py) {
                    b.shift(dx > 0 ? px : -px, 0);
                } else {
                    b.shift(0, dy > 0 ? py : -py);
                }
            }
        }
    }

    /** Sépare deux boules qui se chevauchent, chacune de la moitié du recouvrement. */
    private static void collideBalls(Ball a, Ball b) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double px = Math.abs(dx) - 2 * Ball.HALF_EXTENT;
        double py = Math.abs(dy) - 2 * Ball.HALF_EXTENT;
        if (px < 0 && py < 0) {
            if (px > py) {
                double s = (dx > 0 ? px : -px) / 2;
                a.shift(s, 0);
                b.shift(-s, 0);
            } else {
                double s = (dy > 0 ? py : -py) / 2;
                a.shift(0, s);
                b.shift(0, -s);
            }
        }
    }

    // ------------------------------------------------------------------ zones

    /** Tuile solide : décor de la carte ou mur posé par le joueur. */
    public boolean isSolid(int tx, int ty) {
        return walls.isWall(tx, ty) || obstacles.isSolid(tx, ty);
    }

    /** Murs posés sur la carte (achetés ou chargés avec le niveau). */
    public WallGrid getWalls() {
        return walls;
    }

    /** Zones fermées par des murs. */
    public ZoneManager getZoneManager() {
        return zoneManager;
    }

    /** Points de construction du joueur. */
    public Economy getEconomy() {
        return economy;
    }

    /** @return l'index de la zone ajoutée */
    public int addZone(RectZone zone) {
        zones.add(zone);
        updateZones();
        return zones.size() - 1;
    }

    /** @return l'index de la première zone contenant le point, ou -1 */
    public int zoneAt(double x, double y) {
        for (int i = 0; i < zones.size(); i++) {
            if (zones.get(i).contains(x, y)) {
                return i;
            }
        }
        return -1;
    }

    public List<RectZone> getZones() {
        return Collections.unmodifiableList(zones);
    }

    // ------------------------------------------------------------------ accès

    public void addListener(SimulationListener l) {
        listeners.add(l);
    }

    public void setObstacles(Obstacles obstacles) {
        this.obstacles = obstacles == null ? Obstacles.NONE : obstacles;
    }

    public void setSpawnPoint(double x, double y) {
        this.spawnX = x;
        this.spawnY = y;
    }

    /** Active ou fige l'errance des boules. Peut être appelé depuis la console. */
    public void setWandering(boolean wandering) {
        this.wandering = wandering;
    }

    public boolean isWandering() {
        return wandering;
    }

    /** Active ou coupe l'apparition automatique. Peut être appelé depuis la console. */
    public void setAutoSpawn(boolean autoSpawn) {
        this.autoSpawn = autoSpawn;
    }

    /** Boules vivantes, en lecture seule. */
    public List<Ball> getBalls() {
        return ballsView;
    }

    public int countAlive(Faction faction) {
        int n = 0;
        for (Ball b : balls) {
            if (b.getFaction() == faction) {
                n++;
            }
        }
        return n;
    }

    public long getTick() {
        return tick;
    }
}
