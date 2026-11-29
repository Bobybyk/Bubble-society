package simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SimulationTest {

    private Simulation sim;
    private final List<String> events = new ArrayList<>();

    @BeforeEach
    void setUp() {
        sim = new Simulation(42L);
        sim.setAutoSpawn(false);
        sim.setWandering(false);
        sim.addListener(
                new SimulationListener() {
                    @Override
                    public void onSpawned(Ball b) {
                        events.add("spawn " + b.getId());
                    }

                    @Override
                    public void onConverted(Ball b, Faction from) {
                        events.add("convert " + b.getId() + " " + from + "->" + b.getFaction());
                    }

                    @Override
                    public void onDied(Ball b) {
                        events.add("die " + b.getId());
                    }
                });
    }

    private void steps(int n) {
        for (int i = 0; i < n; i++) {
            sim.step();
        }
    }

    // ------------------------------------------------------------------ PV

    @Test
    void outsideZoneLosesOneHpPerSecond() {
        Ball b = sim.spawn(Faction.BLUE, 10, -10, 30, 0, 1);
        steps(Simulation.TICKS_PER_SECOND - 1);
        assertEquals(30, b.getHp());
        steps(1);
        assertEquals(29, b.getHp());
        steps(4 * Simulation.TICKS_PER_SECOND);
        assertEquals(25, b.getHp());
    }

    /** Ancien bug de GameTimer : les secondes paires faisaient apparaître sans baisser les PV. */
    @Test
    void spawnSecondsStillDecreaseHp() {
        sim.setAutoSpawn(true);
        Ball b = sim.spawn(Faction.BLUE, 500, -500, 40, 0, 1);
        steps(10 * Simulation.TICKS_PER_SECOND);
        assertEquals(30, b.getHp(), "une perte de PV par seconde, y compris les secondes d'apparition");
        assertTrue(sim.getBalls().size() >= 1 + 5, "5 vagues d'apparition en 10 secondes");
    }

    @Test
    void ballDiesAtZeroHpAndLeavesSimulation() {
        Ball b = sim.spawn(Faction.BLUE, 10, -10, 2, 0, 1);
        steps(2 * Simulation.TICKS_PER_SECOND);
        assertFalse(b.isAlive());
        assertEquals(0, b.getHp());
        assertFalse(sim.getBalls().contains(b));
        assertTrue(events.contains("die " + b.getId()));
    }

    // ------------------------------------------------------------------ zones

    /** Ancien bug : la zone n'était jamais rattachée aux boules, et le test sur y était inversé. */
    @Test
    void ballInsideZoneIsAttachedAndKeepsItsHp() {
        // murs de la tuile (0,0) à la tuile (10,10) : intérieur x dans ]0;20[, y dans ]-20;0[
        int zoneId = sim.addZone(RectZone.fromTiles(0, 10, 0, 10));
        Ball inside = sim.spawn(Faction.BLUE, 10, -10, 30, 0, 1);
        Ball outside = sim.spawn(Faction.BLUE, 40, -40, 30, 0, 1);

        assertEquals(zoneId, inside.getZoneId());
        assertTrue(inside.isInZone());
        assertFalse(outside.isInZone());

        steps(5 * Simulation.TICKS_PER_SECOND);
        assertEquals(30, inside.getHp());
        assertEquals(25, outside.getHp());
    }

    @Test
    void zoneMembershipFollowsPosition() {
        sim.addZone(RectZone.fromTiles(0, 10, 0, 10));
        Ball b = sim.spawn(Faction.BLUE, 40, -40, 30, 0, 1);
        assertFalse(b.isInZone());
        b.moveTo(5, -5);
        sim.step();
        assertTrue(b.isInZone());
    }

    @Test
    void rectZoneUsesWorldCoordinates() {
        RectZone z = RectZone.fromTiles(2, 6, 3, 8);
        assertEquals(4, z.getMinX());
        assertEquals(12, z.getMaxX());
        assertEquals(-16, z.getMinY());
        assertEquals(-6, z.getMaxY());
        assertTrue(z.contains(8, -10));
        assertFalse(z.contains(8, 10), "y positif est hors de la carte");
        assertFalse(z.contains(4, -10), "sur le mur n'est pas dedans");
    }

    // ------------------------------------------------------------------ conversion

    @Test
    void lowHpBlueConvertsToGreenOrRedKeepingTheSameBall() {
        Ball b = sim.spawn(Faction.BLUE, 10, -10, 10, 20, 1);
        sim.step();
        assertTrue(b.isConverting());
        assertEquals(Faction.BLUE, b.getFaction());

        steps(Simulation.CONVERSION_TICKS);
        assertFalse(b.isConverting());
        assertTrue(b.getFaction() == Faction.RED || b.getFaction() == Faction.GREEN);
        assertSame(b, sim.getBalls().get(0));
        assertTrue(events.contains("convert " + b.getId() + " BLUE->" + b.getFaction()));
    }

    @Test
    void healthyBlueDoesNotConvert() {
        Ball b = sim.spawn(Faction.BLUE, 10, -10, 30, 5, 1);
        steps(3 * Simulation.TICKS_PER_SECOND);
        assertFalse(b.isConverting());
        assertEquals(Faction.BLUE, b.getFaction());
    }

    /** Ancien bug : insurgentToFollower castait un Insurgent en Follower (ClassCastException). */
    @Test
    void redCanBeConvertedBackToBlue() {
        Ball b = sim.spawn(Faction.RED, 10, -10, 30, 5, 1);
        sim.convert(b);
        assertEquals(Faction.BLUE, b.getFaction());
        assertEquals(30, b.getHp());
        assertEquals(5, b.getWill());
        assertTrue(events.contains("convert " + b.getId() + " RED->BLUE"));
    }

    @Test
    void redWithLowHpStaysRed() {
        Ball b = sim.spawn(Faction.RED, 10, -10, 10, 20, 1);
        steps(3 * Simulation.TICKS_PER_SECOND);
        assertEquals(Faction.RED, b.getFaction());
        assertFalse(b.isConverting());
    }

    // ------------------------------------------------------------------ pas de temps fixe

    @Test
    void advanceRunsFixedStepsAndKeepsRemainder() {
        assertEquals(0, sim.advance(Simulation.TICK / 2));
        assertEquals(1, sim.advance(Simulation.TICK / 2 + 1e-9));
        assertEquals(6, sim.advance(0.1 + 1e-9));
        assertEquals(7, sim.getTick());
    }

    @Test
    void advanceDropsBacklogAfterLongPause() {
        assertEquals(Simulation.MAX_STEPS_PER_ADVANCE, sim.advance(5.0));
        assertEquals(0, sim.advance(0));
    }

    @Test
    void sameSeedGivesSameWorld() {
        assertEquals(run(7L), run(7L));
        assertNotEquals(run(7L), run(8L));
    }

    private String run(long seed) {
        Simulation s = new Simulation(seed);
        for (int i = 0; i < 20; i++) {
            s.spawnRandom(Faction.BLUE, 100 + 3 * i, -100);
        }
        for (int i = 0; i < 30 * Simulation.TICKS_PER_SECOND; i++) {
            s.step();
        }
        return s.getBalls().toString();
    }

    // ------------------------------------------------------------------ apparition et errance

    @Test
    void multiSpawnCreatesOneToFiveBlueBallsAtSpawnPoint() {
        // 25 x 5 au plus : on reste sous le plafond de population
        for (int i = 0; i < 25; i++) {
            int before = sim.getBalls().size();
            int n = sim.multiSpawn();
            assertTrue(n >= 1 && n <= 5);
            assertEquals(before + n, sim.getBalls().size());
        }
        for (Ball b : sim.getBalls()) {
            assertEquals(Faction.BLUE, b.getFaction());
            assertTrue(b.getHp() >= 25 && b.getHp() <= 50);
            assertTrue(b.getWill() >= 5 && b.getWill() <= b.getHp());
        }
    }

    @Test
    void wanderingCanBeFrozen() {
        Ball b = sim.spawn(Faction.BLUE, 100, -100, 50, 0, 1);
        steps(100);
        assertEquals(100, b.getX());
        assertEquals(-100, b.getY());
        assertFalse(b.isMoving());

        sim.setWandering(true);
        steps(100);
        assertTrue(b.getX() != 100 || b.getY() != -100);
    }

    @Test
    void wanderingStaysInsideMapQuadrant() {
        sim.setWandering(true);
        for (int i = 0; i < 10; i++) {
            sim.spawn(Faction.BLUE, 0.5, -0.5, 50, 0, 1);
        }
        for (int i = 0; i < 20 * Simulation.TICKS_PER_SECOND; i++) {
            sim.step();
            for (Ball b : sim.getBalls()) {
                assertTrue(b.getX() >= 0 && b.getY() <= 0, b.toString());
            }
        }
    }

    // ------------------------------------------------------------------ collisions

    @Test
    void overlappingBallsArePushedApart() {
        Ball a = sim.spawn(Faction.BLUE, 10, -10, 50, 0, 1);
        Ball b = sim.spawn(Faction.BLUE, 10.5, -10.2, 50, 0, 1);
        sim.step();
        double dx = Math.abs(a.getX() - b.getX());
        double dy = Math.abs(a.getY() - b.getY());
        assertTrue(dx >= 2 - 1e-9 || dy >= 2 - 1e-9, "a=" + a + " b=" + b);
    }

    @Test
    void ballIsPushedOutOfSolidTile() {
        // mur en tuile (5,5) : centre (10,-10), demi-taille 1
        sim.setObstacles((tx, ty) -> tx == 5 && ty == 5);
        Ball b = sim.spawn(Faction.BLUE, 10.5, -10, 50, 0, 1);
        sim.step();
        assertTrue(Math.abs(b.getX() - 10) >= 2 - 1e-9 || Math.abs(b.getY() + 10) >= 2 - 1e-9, b.toString());
    }

    // ------------------------------------------------------------------ indépendance du rendu

    @Test
    void simulationPackageDoesNotDependOnRendering() throws IOException {
        Path dir = Paths.get("src/main/java/simulation");
        assertTrue(Files.isDirectory(dir), "lancer depuis le dossier app/");
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                for (String line : Files.readAllLines(p)) {
                    if (line.startsWith("import ")) {
                        assertTrue(
                                line.startsWith("import java.") || line.startsWith("import static java.")
                                        || line.startsWith("import simulation.")
                                        // façade de logs, sans lien avec le rendu
                                        || line.startsWith("import org.slf4j."),
                                p + " : " + line);
                    }
                }
            }
        }
    }
}
