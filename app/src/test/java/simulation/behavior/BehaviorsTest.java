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

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;
import simulation.zone.Cell;
import simulation.zone.Zone;
import simulation.zone.ZoneType;

/** Comportements des quatre couleurs, dans la vraie simulation avec des zones fermées par des murs. */
class BehaviorsTest {
    private Simulation sim;

    @BeforeEach
    void setUp() {
        sim = new Simulation(42L);
        sim.setAutoSpawn(false);
        sim.setWandering(true); // l'errance porte les comportements
    }

    @AfterEach
    void restoreConfig() {
        BehaviorConfig.GREEN_TO_RED_CHANCE = 0.05;
        BehaviorConfig.POPULATION_CAP = 150;
    }

    private void seconds(double s) {
        for (int i = 0; i < s * Simulation.TICKS_PER_SECOND; i++) {
            sim.step();
        }
    }

    /** Murs autour des tuiles intérieures [x0, x1] x [y0, y1], posés gratuitement. */
    private Zone ring(int x0, int y0, int x1, int y1, ZoneType type) {
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            sim.getWalls().place(x, y0 - 1);
            sim.getWalls().place(x, y1 + 1);
        }
        for (int y = y0; y <= y1; y++) {
            sim.getWalls().place(x0 - 1, y);
            sim.getWalls().place(x1 + 1, y);
        }
        sim.getZoneManager().refresh();
        Zone z = sim.getZoneManager().zoneAt(x0, y0);
        assertNotNull(z);
        z.setType(type);
        return z;
    }

    private Zone zone(int id) {
        for (Zone z : sim.getZoneManager().zones()) {
            if (z.id() == id) {
                return z;
            }
        }
        return null;
    }

    private Ball onTile(Faction f, int tx, int ty, int hp) {
        return sim.spawn(f, tx * 2, -ty * 2, hp, 0, 1);
    }

    @Test
    void greenSeesZoneWarnsAnotherGreenAndBothJoin() {
        Zone gen = ring(10, 10, 13, 13, ZoneType.GENERATION);
        Ball seer = onTile(Faction.GREEN, 5, 11, 40); // 4 tuiles du mur
        Ball friend = onTile(Faction.GREEN, 0, 11, 40); // 9 tuiles du mur : ne la voit pas
        sim.step();
        assertEquals(BallState.JOIN_ZONE, seer.getMind().state());
        assertEquals(BallState.JOIN_ZONE, friend.getMind().state(), "la verte doit être prévenue");
        seconds(20);
        assertEquals(gen.id(), seer.getWallZone().id());
        assertEquals(gen.id(), friend.getWallZone().id());
        assertEquals(BallState.IN_ZONE, friend.getMind().state());
    }

    @Test
    void blueIgnoresRegenerationZone() {
        ring(10, 10, 13, 13, ZoneType.REGENERATION);
        Ball blue = onTile(Faction.BLUE, 6, 11, 40);
        sim.step();
        assertNotEquals(BallState.JOIN_ZONE, blue.getMind().state());
    }

    @Test
    void blueExpelsGreenFromFullGenerationZone() {
        Zone gen = ring(10, 10, 11, 11, ZoneType.GENERATION); // 4 tuiles : 1 place
        Ball green = onTile(Faction.GREEN, 10, 10, 40);
        sim.step();
        assertNotNull(green.getWallZone());
        Ball blue = onTile(Faction.BLUE, 5, 10, 40);
        seconds(15);
        assertNotNull(blue.getWallZone());
        assertEquals(gen.id(), blue.getWallZone().id());
        assertNull(green.getWallZone());
        assertFalse(zone(gen.id()).contains(Behaviors.tileX(green.getX()), Behaviors.tileY(green.getY())));
    }

    @Test
    void redStealsHpFromBlue() {
        Ball red = sim.spawn(Faction.RED, 10, -10, 40, 0, 1);
        Ball blue = sim.spawn(Faction.BLUE, 16, -10, 40, 0, 1);
        seconds(4);
        assertTrue(red.getHp() > 40, "la rouge a volé des PV : " + red);
        assertTrue(blue.getHp() < 34, "la bleue a perdu des PV : " + blue);
    }

    @Test
    void redWarnsOtherRedsOfPrey() {
        Ball seer = sim.spawn(Faction.RED, 20, -20, 40, 0, 1);
        Ball friend = sim.spawn(Faction.RED, 8, -20, 40, 0, 1);
        sim.spawn(Faction.GREEN, 32, -20, 40, 0, 1); // 24 unités de friend : hors de vue
        sim.step();
        assertEquals(BallState.ATTACK_BALL, seer.getMind().state());
        assertEquals(BallState.ATTACK_BALL, friend.getMind().state());
    }

    @Test
    void lonelyRedFleesYellow() {
        Ball red = sim.spawn(Faction.RED, 40, -40, 40, 0, 1);
        sim.spawn(Faction.YELLOW, 48, -40, 40, 0, 1);
        sim.step();
        assertEquals(BallState.FLEE, red.getMind().state());
        seconds(1);
        assertTrue(red.getX() < 40, "la rouge s'éloigne : " + red);
    }

    @Test
    void redPackAttacksYellow() {
        Ball r1 = sim.spawn(Faction.RED, 40, -40, 40, 0, 1);
        sim.spawn(Faction.RED, 40, -43, 40, 0, 1);
        sim.spawn(Faction.RED, 40, -37, 40, 0, 1);
        sim.spawn(Faction.YELLOW, 48, -40, 40, 0, 1);
        sim.step();
        assertEquals(BallState.ATTACK_BALL, r1.getMind().state());
    }

    @Test
    void yellowAttacksRedAndHealsItself() {
        Ball yellow = sim.spawn(Faction.YELLOW, 40, -40, 40, 0, 1);
        Ball red = sim.spawn(Faction.RED, 46, -40, 30, 0, 1);
        seconds(10);
        assertTrue(!red.isAlive() || red.getHp() < 20, red.toString());
        assertTrue(yellow.getHp() > 40, "la jaune regagne des PV en frappant : " + yellow);
    }

    @Test
    void yellowsLoseHpHalfAsFast() {
        Ball yellow = sim.spawn(Faction.YELLOW, 40, -40, 40, 0, 1);
        Ball green = sim.spawn(Faction.GREEN, 200, -200, 40, 0, 1);
        seconds(10);
        assertEquals(30, green.getHp());
        assertEquals(35, yellow.getHp());
    }

    @Test
    void yellowStaysNearItsZone() {
        Zone home = ring(20, 20, 23, 23, ZoneType.YELLOW);
        Ball yellow = sim.spawnYellow(home, 60);
        for (int i = 0; i < 60 * Simulation.TICKS_PER_SECOND; i++) {
            sim.step();
            double d = Math.hypot(yellow.getX() - 2 * home.centerX(), yellow.getY() + 2 * home.centerY());
            assertTrue(d <= BehaviorConfig.leash() + 10, "trop loin : " + d);
        }
    }

    @Test
    void yellowPlacedInItsZoneGuardsItFromOutside() {
        Zone home = ring(20, 20, 23, 23, ZoneType.GENERATION);
        Ball yellow = sim.spawnYellow(home, 60);
        sim.step();
        assertNull(sim.getZoneManager().zoneAt(tileOf(yellow.getX()), tileOf(-yellow.getY())),
                "la jaune ne doit pas rester enfermée : " + yellow);
        for (int i = 0; i < 30 * Simulation.TICKS_PER_SECOND; i++) {
            sim.step();
            assertNull(yellow.getWallZone(), "une jaune remise ne rentre pas dans une zone de génération");
        }
        assertTrue(
                distToWalls(yellow, home) <= BehaviorConfig.patrol() + 4,
                "la jaune patrouille près des murs : " + distToWalls(yellow, home));
    }

    @Test
    void yellowLeavesByTheWallNearestToTheClick() {
        Zone home = ring(20, 20, 29, 23, ZoneType.GENERATION); // 10 x 4 tuiles
        Ball left = sim.spawnYellow(home, 60, 20, 21);
        Ball right = sim.spawnYellow(home, 60, 29, 22);
        sim.step();
        assertTrue(tileOf(left.getX()) < 20, "sortie par le mur de gauche : " + left);
        assertTrue(tileOf(right.getX()) > 29, "sortie par le mur de droite : " + right);
    }

    @Test
    void yellowPlacedInItsZoneAttacksAnApproachingRed() {
        Zone home = ring(20, 20, 23, 23, ZoneType.GENERATION);
        Ball yellow = sim.spawnYellow(home, 60);
        Ball red = onTile(Faction.RED, 14, 21, 30);
        seconds(15);
        assertTrue(red.getHp() < 30 || !red.isAlive(), "la jaune sort et frappe la rouge : " + red);
        assertNull(yellow.getWallZone());
    }

    @Test
    void threeRedsConvertALargeRegenerationZone() {
        Zone regen = ring(10, 10, 21, 15, ZoneType.REGENERATION); // 72 tuiles : 3 rouges
        onTile(Faction.RED, 6, 11, 100);
        onTile(Faction.RED, 6, 12, 100);
        onTile(Faction.RED, 6, 13, 100);
        seconds(40);
        assertEquals(ZoneType.RED_GENERATION, zone(regen.id()).getType());
    }

    @Test
    void redGoesForTheNearbyWallRatherThanAFarBlue() {
        ring(10, 10, 11, 11, ZoneType.GENERATION);
        Ball red = onTile(Faction.RED, 7, 10, 100); // 2 tuiles du mur
        onTile(Faction.BLUE, 7, 4, 100); // 6 tuiles de la rouge
        sim.step();
        assertEquals(BallState.ATTACK_ZONE, red.getMind().state());
    }

    private static int tileOf(double v) {
        return (int) Math.floor(v / 2 + 0.5);
    }

    private static double distToWalls(Ball b, Zone z) {
        double best = Double.MAX_VALUE;
        for (long c : z.borderCells()) {
            best = Math.min(best, Math.hypot(b.getX() - 2 * Cell.x(c), b.getY() + 2 * Cell.y(c)));
        }
        return best;
    }

    @Test
    void singleRedOpensGenerationZone() {
        ring(10, 10, 11, 11, ZoneType.GENERATION);
        Ball red = onTile(Faction.RED, 5, 10, 100);
        seconds(20);
        assertTrue(sim.getZoneManager().zones().isEmpty(), "un mur est tombé, la zone est ouverte");
        assertTrue(red.getHp() <= 60, "attaquer un mur coûte des PV : " + red);
    }

    @Test
    void oneRedCannotConvertRegenerationZoneButAPackCan() {
        Zone regen = ring(10, 10, 13, 13, ZoneType.REGENERATION); // 16 tuiles : 2 rouges
        onTile(Faction.RED, 6, 11, 100);
        seconds(5);
        assertEquals(ZoneType.REGENERATION, zone(regen.id()).getType());
        for (long c : regen.borderCells()) {
            assertEquals(50, sim.getWalls().hp(Cell.x(c), Cell.y(c)), "une rouge seule attend");
        }
        onTile(Faction.RED, 6, 12, 100);
        onTile(Faction.RED, 6, 10, 100);
        seconds(30);
        assertNotNull(zone(regen.id()), "la zone n'est pas détruite");
        assertEquals(ZoneType.RED_GENERATION, zone(regen.id()).getType());
    }

    @Test
    void lowHpGreenTurnsRed() {
        BehaviorConfig.GREEN_TO_RED_CHANCE = 1.0;
        Ball g = sim.spawn(Faction.GREEN, 100, -100, 14, 0, 1);
        seconds(1.1);
        assertEquals(Faction.RED, g.getFaction());
    }

    @Test
    void bluesStopSpawningAtPopulationCap() {
        BehaviorConfig.POPULATION_CAP = 10;
        sim.setAutoSpawn(true);
        seconds(30);
        assertEquals(10, sim.getBalls().size());
    }

    @Test
    void gameEndsWhenNoBlueCanComeBack() {
        sim.getEconomy().spend(sim.getEconomy().points());
        sim.spawn(Faction.BLUE, 100, -100, 2, 0, 1);
        sim.spawn(Faction.RED, 300, -300, 80, 0, 1);
        seconds(4);
        GameOutcome out = sim.getOutcome();
        assertNotNull(out);
        assertTrue(out.causes().contains(GameOutcome.Cause.REDS_CONTROL_GENERATION));
        assertTrue(out.causes().contains(GameOutcome.Cause.TOO_FEW_GREENS));
    }

    @Test
    void gameGoesOnWhileAGenerationZoneExists() {
        ring(10, 10, 13, 13, ZoneType.GENERATION);
        sim.getEconomy().spend(sim.getEconomy().points());
        sim.spawn(Faction.BLUE, 100, -100, 2, 0, 1);
        seconds(4);
        assertNull(sim.getOutcome());
    }

    @Test
    void fiveMinutesOfPlayStayConsistent() {
        ring(10, 10, 17, 17, ZoneType.GENERATION);
        ring(25, 10, 30, 15, ZoneType.REGENERATION);
        Zone yz = ring(10, 25, 13, 28, ZoneType.YELLOW);
        sim.spawnYellow(yz, 60);
        sim.spawnYellow(yz, 60);
        for (int i = 0; i < 6; i++) {
            sim.spawn(Faction.RED, 80 + 3 * i, -80, 40, 0, 1);
        }
        sim.setSpawnPoint(40, -40);
        sim.setAutoSpawn(true);
        for (int t = 0; t < 300 * Simulation.TICKS_PER_SECOND; t++) {
            sim.step();
        }
        Map<Faction, Integer> census = new EnumMap<>(Faction.class);
        for (Ball b : sim.getBalls()) {
            assertTrue(b.isAlive() && b.getHp() > 0, b.toString());
            assertTrue(b.getX() >= 0 && b.getY() <= 0, b.toString());
            census.merge(b.getFaction(), 1, Integer::sum);
            if (b.getWallZone() != null) {
                assertTrue(b.getWallZone().occupants().contains(b));
            }
        }
        for (Zone z : sim.getZoneManager().zones()) {
            assertTrue(z.occupants().size() <= z.capacity());
        }
        System.err.println("Après 300 s : " + census + ", zones=" + sim.getZoneManager().zones().size()
                + ", points=" + Math.round(sim.getEconomy().points()) + ", " + sim.getOutcome());
    }
}
