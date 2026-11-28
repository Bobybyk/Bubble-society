package simulation.economy;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import simulation.TestBall;
import simulation.zone.BallColor;
import simulation.zone.WallGrid;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;
import simulation.zone.ZoneType;

class EconomyTest {

    static List<int[]> ring(int x0, int y0, int x1, int y1) {
        List<int[]> cells = new ArrayList<>();
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            cells.add(new int[] {x, y0 - 1});
            cells.add(new int[] {x, y1 + 1});
        }
        for (int y = y0; y <= y1; y++) {
            cells.add(new int[] {x0 - 1, y});
            cells.add(new int[] {x1 + 1, y});
        }
        return cells;
    }

    @Test
    void buyingWallsCostsPointsAndCreatesZone() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        assertEquals(20, e.buyWalls(ring(0, 0, 3, 3)));
        assertEquals(1000 - 20 * Economy.WALL_COST, e.points(), 1e-9);
        assertEquals(1, m.zones().size());
        assertFalse(e.buyWall(-1, -1)); // déjà un mur
    }

    @Test
    void cannotBuyWithoutPoints() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, Economy.WALL_COST * 3);
        assertEquals(0, e.buyWalls(ring(0, 0, 0, 0)));
        assertEquals(0, m.walls().count());
        assertTrue(e.buyWall(5, 5));
    }

    @Test
    void generationZoneProducesNetQuarterOfHp() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        double before = e.points();
        TestBall b = new TestBall(BallColor.BLUE, 40);
        m.zones().get(0).tryEnter(b);
        e.advance(Economy.PERIOD_SECONDS);
        // production 40/2*0.1 = 2, coût 1, net +1
        assertEquals(before + 1, e.points(), 1e-9);
        assertEquals(42, b.hp);
    }

    @Test
    void regenerationZoneCostsAndHeals() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        Zone z = m.zones().get(0);
        m.assignType(z, ZoneType.REGENERATION);
        double before = e.points();
        TestBall g = new TestBall(BallColor.GREEN, 40);
        z.tryEnter(g);
        e.period();
        assertEquals(before - 1, e.points(), 1e-9);
        assertEquals(42, g.hp);
    }

    @Test
    void yellowZoneOnlyHealsYellow() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        Zone z = m.zones().get(0);
        m.assignType(z, ZoneType.YELLOW);
        TestBall y = new TestBall(BallColor.YELLOW, 40);
        TestBall b = new TestBall(BallColor.BLUE, 40);
        z.tryEnter(y);
        z.tryEnter(b);
        double before = e.points();
        e.period();
        assertEquals(42, y.hp);
        assertEquals(40, b.hp);
        assertEquals(before - 1, e.points(), 1e-9);
    }

    @Test
    void unpaidZoneStopsHealingAndPointsStayPositive() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        Zone z = m.zones().get(0);
        m.assignType(z, ZoneType.REGENERATION);
        TestBall g = new TestBall(BallColor.GREEN, 40);
        z.tryEnter(g);
        Economy broke = new Economy(m, 0.5);
        broke.period();
        assertEquals(0.5, broke.points(), 1e-9);
        assertEquals(40, g.hp);
    }

    @Test
    void generationPaysForRegenerationInSamePeriod() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        e.buyWalls(ring(10, 0, 13, 3));
        Zone regen = m.zoneAt(0, 0);
        m.assignType(regen, ZoneType.REGENERATION);
        regen.tryEnter(new TestBall(BallColor.GREEN, 40)); // coûte 1
        m.zoneAt(10, 0).tryEnter(new TestBall(BallColor.BLUE, 40)); // net +1
        Economy zero = new Economy(m, 0);
        zero.period();
        assertEquals(0, zero.points(), 1e-9);
        assertEquals(2, zero.lastIncome(), 1e-9);
        assertEquals(2, zero.lastExpense(), 1e-9);
    }

    @Test
    void redZoneCostsNothing() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 3, 3));
        Zone z = m.zones().get(0);
        z.setType(ZoneType.RED_GENERATION);
        TestBall r = new TestBall(BallColor.RED, 40);
        z.tryEnter(r);
        double before = e.points();
        e.advance(2.5);
        assertEquals(before, e.points(), 1e-9);
        assertEquals(44, r.hp);
    }

    @Test
    void sellWallRefundsHalfAndOpensZone() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        e.buyWalls(ring(0, 0, 0, 0));
        double before = e.points();
        assertTrue(e.sellWall(1, 0));
        assertFalse(e.sellWall(1, 0));
        assertEquals(before + Economy.WALL_REFUND, e.points(), 1e-9);
        assertTrue(m.zones().isEmpty());
    }

    @Test
    void rectangleZoneIsBuiltWithItsType() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 1000);
        assertEquals(20 * Economy.WALL_COST, e.rectangleCost(5, 5, 0, 0), 1e-9);
        Zone z = e.buildRectangleZone(5, 5, 0, 0, ZoneType.REGENERATION);
        assertNotNull(z);
        assertEquals(16, z.size());
        assertEquals(ZoneType.REGENERATION, z.getType());
        assertEquals(1000 - 20 * Economy.WALL_COST, e.points(), 1e-9);
        // contour trop fin : pas d'intérieur, rien n'est acheté
        assertNull(e.buildRectangleZone(10, 0, 11, 5, ZoneType.GENERATION));
        assertEquals(1000 - 20 * Economy.WALL_COST, e.points(), 1e-9);
    }

    @Test
    void rectangleZoneRefusedWithoutPoints() {
        ZoneManager m = new ZoneManager(new WallGrid());
        Economy e = new Economy(m, 50);
        assertNull(e.buildRectangleZone(0, 0, 4, 4, ZoneType.GENERATION));
        assertEquals(0, m.walls().count());
    }
}
