package audio;

import java.util.List;
import java.util.concurrent.atomic.AtomicIntegerArray;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;
import simulation.SimulationListener;
import simulation.behavior.BallState;

/**
 * Pont entre la simulation et la musique. La simulation ne joue aucun son : elle compte ce qui se
 * passe (coups, conversions, murs...) et résume l'ambiance (population, part de rouges, combats).
 * Le chef d'orchestre ({@link Conductor}) relève ces compteurs à chaque double croche, sur le
 * thread audio.
 *
 * <p>Aucune allocation : compteurs atomiques et champs volatils. Les méthodes du listener et
 * {@link #sample} sont appelées sur le thread de la simulation, {@link #take} et les accesseurs sur
 * le thread audio.
 */
public final class MusicEvents implements SimulationListener {

    public static final int SPAWN = 0;
    /** coup porté par une rouge */
    public static final int RED_HIT = 1;
    /** coup porté par une jaune */
    public static final int YELLOW_HIT = 2;
    /** somme des PV retirés par les coups */
    public static final int DAMAGE = 3;
    /** une boule devient rouge */
    public static final int TO_RED = 4;
    /** une boule devient bleue ou verte */
    public static final int TO_GOOD = 5;
    public static final int WALL_HIT = 6;
    public static final int WALL_DOWN = 7;
    public static final int DEATH = 8;
    public static final int COUNT = 9;

    /** relevé de l'ambiance toutes les 15 étapes (4 fois par seconde) */
    private static final int SAMPLE_PERIOD = 15;

    private final AtomicIntegerArray counts = new AtomicIntegerArray(COUNT);

    private volatile int population;
    private volatile float redShare;
    private volatile float yellowShare;
    private volatile float fightShare;
    private volatile float movingShare;

    // ------------------------------------------------------------------ côté simulation

    @Override
    public void onSpawned(Ball ball) {
        counts.incrementAndGet(SPAWN);
    }

    @Override
    public void onConverted(Ball ball, Faction from) {
        Faction to = ball.getFaction();
        if (to == Faction.RED) {
            counts.incrementAndGet(TO_RED);
        } else if (to == Faction.BLUE || to == Faction.GREEN) {
            counts.incrementAndGet(TO_GOOD);
        }
    }

    @Override
    public void onDied(Ball ball) {
        counts.incrementAndGet(DEATH);
    }

    @Override
    public void onHit(Ball attacker, Ball target, int dealt) {
        counts.incrementAndGet(attacker.getFaction() == Faction.YELLOW ? YELLOW_HIT : RED_HIT);
        counts.addAndGet(DAMAGE, dealt);
    }

    @Override
    public void onWallHit(Ball attacker, int tx, int ty, int dealt, boolean destroyed) {
        counts.incrementAndGet(WALL_HIT);
        if (destroyed) {
            counts.incrementAndGet(WALL_DOWN);
        }
    }

    /** À appeler après chaque pas de simulation, sous le même verrou. */
    public void sample(Simulation sim) {
        if (sim.getTick() % SAMPLE_PERIOD != 0) {
            return;
        }
        List<Ball> balls = sim.getBalls();
        int n = balls.size();
        int reds = 0;
        int yellows = 0;
        int fighting = 0;
        int moving = 0;
        for (int i = 0; i < n; i++) {
            Ball b = balls.get(i);
            Faction f = b.getFaction();
            if (f == Faction.RED) {
                reds++;
            } else if (f == Faction.YELLOW) {
                yellows++;
            }
            BallState s = b.getMind().state();
            if (s == BallState.ATTACK_BALL || s == BallState.ATTACK_ZONE || s == BallState.FLEE) {
                fighting++;
            }
            if (b.isMoving()) {
                moving++;
            }
        }
        float inv = n == 0 ? 0 : 1f / n;
        population = n;
        redShare = reds * inv;
        yellowShare = yellows * inv;
        fightShare = fighting * inv;
        movingShare = moving * inv;
    }

    // ------------------------------------------------------------------ côté audio

    /** Lit et remet à zéro le compteur d'un type d'événement. */
    public int take(int type) {
        return counts.getAndSet(type, 0);
    }

    public int population() {
        return population;
    }

    public float redShare() {
        return redShare;
    }

    public float yellowShare() {
        return yellowShare;
    }

    public float fightShare() {
        return fightShare;
    }

    public float movingShare() {
        return movingShare;
    }
}
