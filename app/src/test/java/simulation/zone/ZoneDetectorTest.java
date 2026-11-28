package simulation.zone;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import simulation.TestBall;

class ZoneDetectorTest {

    /** Anneau de murs autour du rectangle intérieur [x0, x1] x [y0, y1]. */
    static void ring(WallGrid g, int x0, int y0, int x1, int y1) {
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            g.place(x, y0 - 1);
            g.place(x, y1 + 1);
        }
        for (int y = y0; y <= y1; y++) {
            g.place(x0 - 1, y);
            g.place(x1 + 1, y);
        }
    }

    @Test
    void noWallsNoZone() {
        assertTrue(ZoneDetector.detect(new WallGrid()).isEmpty());
    }

    @Test
    void closedSquareIsAZone() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 3, 3);
        ZoneManager m = new ZoneManager(g);
        assertEquals(1, m.zones().size());
        Zone z = m.zones().get(0);
        assertEquals(16, z.size());
        assertEquals(4, z.capacity());
        assertTrue(z.contains(0, 0));
        assertTrue(z.contains(3, 3));
        assertFalse(z.contains(4, 4));
        assertEquals(1.5, z.centerX(), 1e-9);
        assertEquals(ZoneManager.DEFAULT_TYPE, z.getType());
    }

    @Test
    void gapOpensZone() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 3, 3);
        g.remove(-1, 2);
        assertTrue(ZoneDetector.detect(g).isEmpty());
    }

    @Test
    void negativeCoordinatesWork() {
        WallGrid g = new WallGrid();
        ring(g, -10, -10, -9, -9);
        ZoneManager m = new ZoneManager(g);
        assertEquals(1, m.zones().size());
        assertNotNull(m.zoneAt(-10, -9));
        assertEquals(1, m.zones().get(0).capacity());
    }

    @Test
    void irregularShapeAndWallSplit() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 6, 2);
        ZoneManager m = new ZoneManager(g);
        Zone big = m.zones().get(0);
        m.assignType(big, ZoneType.REGENERATION);
        // un mur au milieu coupe la zone en deux
        for (int y = 0; y <= 2; y++) {
            g.place(3, y);
        }
        m.refresh();
        assertEquals(2, m.zones().size());
        for (Zone z : m.zones()) {
            assertEquals(9, z.size());
            assertEquals(ZoneType.REGENERATION, z.getType());
        }
    }

    @Test
    void diagonalWallIsTight() {
        // losange en escalier : les murs ne se touchent que par les coins
        WallGrid g = new WallGrid();
        g.place(0, -1);
        g.place(1, 0);
        g.place(0, 1);
        g.place(-1, 0);
        ZoneManager m = new ZoneManager(g);
        assertEquals(1, m.zones().size());
        assertEquals(1, m.zones().get(0).size());
    }

    @Test
    void nestedZones() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 10, 10);
        ring(g, 4, 4, 5, 5);
        ZoneManager m = new ZoneManager(g);
        assertEquals(2, m.zones().size());
        assertNotSame(m.zoneAt(0, 0), m.zoneAt(4, 4));
        assertEquals(4, m.zoneAt(4, 4).size());
        assertEquals(121 - 16, m.zoneAt(0, 0).size());
    }

    @Test
    void capacityAndOccupants() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 1, 1); // 4 tuiles -> 1 place
        Zone z = new ZoneManager(g).zones().get(0);
        TestBall a = new TestBall(BallColor.GREEN, 50);
        TestBall b = new TestBall(BallColor.BLUE, 50);
        assertTrue(z.tryEnter(a));
        assertFalse(z.tryEnter(b));
        assertTrue(z.replace(a, b));
        assertEquals(b, z.occupants().get(0));
    }

    @Test
    void destroyedWallOpensZoneAndHp() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 0, 0);
        ZoneManager m = new ZoneManager(g);
        Zone z = m.zones().get(0);
        assertEquals(4 * WallGrid.WALL_MAX_HP, z.hp());
        assertEquals(WallGrid.WALL_MAX_HP, g.damage(1, 0, 1000));
        assertEquals(0, z.hp());
        m.refresh();
        assertTrue(m.zones().isEmpty());
    }

    @Test
    void occupantsKeptOnUnrelatedWallChange() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 3, 3);
        ZoneManager m = new ZoneManager(g);
        TestBall a = new TestBall(BallColor.BLUE, 50);
        m.zones().get(0).tryEnter(a);
        int id = m.zones().get(0).id();
        g.place(100, 100);
        m.refresh();
        assertEquals(id, m.zones().get(0).id());
        assertSame(m.zones().get(0), m.zoneOf(a));
    }

    @Test
    void playerCannotTakeRedZone() {
        WallGrid g = new WallGrid();
        ring(g, 0, 0, 0, 0);
        ZoneManager m = new ZoneManager(g);
        Zone z = m.zones().get(0);
        assertFalse(m.assignType(z, ZoneType.RED_GENERATION));
        z.setType(ZoneType.RED_GENERATION);
        assertFalse(m.assignType(z, ZoneType.GENERATION));
    }
}
