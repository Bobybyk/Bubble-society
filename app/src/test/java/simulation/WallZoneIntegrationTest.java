package simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import simulation.economy.Economy;
import simulation.zone.Zone;
import simulation.zone.ZoneType;

/** Zones fermées par des murs et économie, branchées sur la simulation. */
class WallZoneIntegrationTest {

    private Simulation sim;

    @BeforeEach
    void setUp() {
        sim = new Simulation(42);
        sim.setWandering(false);
        sim.setAutoSpawn(false);
    }

    /** Achète l'anneau de murs autour des tuiles [x0, x1] x [y0, y1]. */
    private int buyRing(int x0, int y0, int x1, int y1) {
        List<int[]> cells = new ArrayList<>();
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            cells.add(new int[] {x, y0 - 1});
            cells.add(new int[] {x, y1 + 1});
        }
        for (int y = y0; y <= y1; y++) {
            cells.add(new int[] {x0 - 1, y});
            cells.add(new int[] {x1 + 1, y});
        }
        return sim.getEconomy().buyWalls(cells);
    }

    /** Centre de la tuile (tx, ty) en coordonnées du monde. */
    private Ball spawnOnTile(int tx, int ty, int hp) {
        return sim.spawn(Faction.BLUE, tx * 2, -ty * 2, hp, 0, 1);
    }

    private void runSeconds(int s) {
        for (int i = 0; i < s * Simulation.TICKS_PER_SECOND; i++) {
            sim.step();
        }
    }

    @Test
    void ballInGenerationZoneHealsAndProduces() {
        assertEquals(20, buyRing(5, 5, 8, 8));
        double afterWalls = sim.getEconomy().points();
        Ball inside = spawnOnTile(6, 6, 40);
        Ball outside = spawnOnTile(20, 20, 40);
        runSeconds(1);

        Zone z = sim.getZoneManager().zoneAt(6, 6);
        assertNotNull(z);
        assertSame(z, inside.getWallZone());
        assertTrue(inside.isInZone());
        assertFalse(outside.isInZone());
        assertEquals(42, inside.getHp());
        assertEquals(39, outside.getHp());
        assertEquals(afterWalls + 40 / 4.0 * Economy.PRODUCTION_FACTOR, sim.getEconomy().points(), 1e-9);
    }

    @Test
    void fullZoneDoesNotAdmit() {
        buyRing(0, 0, 1, 1); // 4 tuiles -> 1 place
        Ball a = spawnOnTile(0, 0, 40);
        Ball b = spawnOnTile(1, 1, 40);
        sim.step();
        assertTrue(a.isInZone());
        assertFalse(b.isInZone());
    }

    @Test
    void wallsAreSolidAndDestroyedWallOpensZone() {
        buyRing(5, 5, 8, 8);
        assertTrue(sim.isSolid(4, 5));
        Ball inside = spawnOnTile(6, 6, 40);
        sim.step();
        assertTrue(inside.isInZone());

        sim.getWalls().damage(4, 6, 1000);
        assertFalse(sim.isSolid(4, 6));
        sim.step();
        assertNull(sim.getZoneManager().zoneAt(6, 6));
        assertFalse(inside.isInZone());
    }

    @Test
    void regenerationZoneCostsPoints() {
        buyRing(5, 5, 6, 6); // 12 murs : il reste 80 points
        Zone z = sim.getZoneManager().zoneAt(5, 5);
        assertTrue(sim.getZoneManager().assignType(z, ZoneType.REGENERATION));
        double before = sim.getEconomy().points();
        spawnOnTile(5, 5, 40);
        runSeconds(1);
        assertEquals(before - 40 / 4.0 * Economy.PRODUCTION_FACTOR, sim.getEconomy().points(), 1e-9);
    }

    @Test
    void deadBallLeavesZone() {
        buyRing(0, 0, 1, 1);
        Ball a = spawnOnTile(0, 0, 40);
        sim.step();
        Zone z = a.getWallZone();
        sim.kill(a);
        assertTrue(z.occupants().isEmpty());
    }
}
