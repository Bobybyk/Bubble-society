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
package simulation.economy;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import simulation.zone.BallColor;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;
import simulation.zone.ZoneOccupant;
import simulation.zone.ZoneType;

/**
 * Points de construction du joueur : production et coût des zones, achat de murs.
 *
 * <p>Règle (règles.md) : une zone de génération produit des points proportionnellement à la moitié
 * des PV de chaque boule présente ; toute zone coûte, par boule présente, la moitié de ce que cette
 * boule peut générer. Donc, par boule de PV {@code hp} et par période :
 *
 * <ul>
 *   <li>production = {@code hp / 2 * PRODUCTION_FACTOR} (zones de génération seulement) ;
 *   <li>coût = {@code hp / 4 * PRODUCTION_FACTOR} (toutes les zones du joueur).
 * </ul>
 *
 * Une zone de génération rapporte ainsi net {@code hp / 4}, une zone de régénération ou jaune
 * coûte {@code hp / 4}.
 */
public class Economy {

    private static final Logger LOG = LoggerFactory.getLogger("society.economy");

    /** HYPOTHÈSE : points de départ, de quoi fermer une ou deux petites zones. */
    public static final double STARTING_POINTS = 200;
    /** HYPOTHÈSE : prix d'un mur. */
    public static final double WALL_COST = 10;
    /** HYPOTHÈSE : un mur retiré par le joueur rend la moitié de son prix. */
    public static final double WALL_REFUND = WALL_COST / 2;
    /** HYPOTHÈSE : facteur entre les PV et les points produits par période. */
    public static final double PRODUCTION_FACTOR = 0.1;
    /** HYPOTHÈSE : PV rendus à chaque boule soignée par période. */
    public static final int HEAL_PER_PERIOD = 2;
    /** HYPOTHÈSE : durée d'une période économique en secondes de jeu. */
    public static final double PERIOD_SECONDS = 1.0;

    private final ZoneManager zones;
    private double points;
    private double accumulator = 0;
    private double lastIncome = 0;
    private double lastExpense = 0;

    public Economy(ZoneManager zones) {
        this(zones, STARTING_POINTS);
    }

    public Economy(ZoneManager zones, double startingPoints) {
        this.zones = zones;
        this.points = startingPoints;
    }

    /** Points de construction disponibles (lu par la fin de partie). */
    public double points() {
        return points;
    }

    public double lastIncome() {
        return lastIncome;
    }

    public double lastExpense() {
        return lastExpense;
    }

    public boolean canAfford(double cost) {
        return points >= cost;
    }

    /** HYPOTHÈSE : prix d'une boule jaune posée par le joueur. */
    public static final double YELLOW_COST = 50;

    /** Débite des points s'il y en a assez. @return false si refusé. */
    public boolean spend(double cost) {
        if (cost < 0 || !canAfford(cost)) {
            LOG.debug("Dépense de {} refusée : {} points", fmt(cost), fmt(points));
            return false;
        }
        points -= cost;
        LOG.debug("Dépense de {} points, reste {}", fmt(cost), fmt(points));
        return true;
    }

    /** Pose un mur s'il y a assez de points. @return false si refusé (pas assez, ou déjà un mur). */
    public boolean buyWall(int x, int y) {
        if (!canAfford(WALL_COST) || zones.walls().isWall(x, y)) {
            return false;
        }
        zones.walls().place(x, y);
        points -= WALL_COST;
        LOG.debug("Mur posé en ({}, {}), reste {} points", x, y, fmt(points));
        zones.refresh();
        return true;
    }

    /**
     * Pose une ligne ou un ensemble de murs d'un coup, tout ou rien.
     *
     * @param cells paires {x, y}
     * @return le nombre de murs posés (0 si pas assez de points pour tous).
     */
    public int buyWalls(List<int[]> cells) {
        List<int[]> todo = new ArrayList<>();
        for (int[] c : cells) {
            if (!zones.walls().isWall(c[0], c[1])) {
                todo.add(c);
            }
        }
        if (!canAfford(WALL_COST * todo.size())) {
            LOG.debug(
                    "{} murs refusés : il faut {} points, il y en a {}",
                    todo.size(),
                    fmt(WALL_COST * todo.size()),
                    fmt(points));
            return 0;
        }
        for (int[] c : todo) {
            zones.walls().place(c[0], c[1]);
        }
        points -= WALL_COST * todo.size();
        LOG.debug("{} murs posés, reste {} points", todo.size(), fmt(points));
        zones.refresh();
        return todo.size();
    }

    /** Retire un mur et rend {@link #WALL_REFUND}. @return false s'il n'y avait pas de mur. */
    public boolean sellWall(int x, int y) {
        if (!zones.walls().remove(x, y)) {
            return false;
        }
        points += WALL_REFUND;
        LOG.debug("Mur ({}, {}) retiré, +{} points", x, y, fmt(WALL_REFUND));
        zones.refresh();
        return true;
    }

    /**
     * Murs à poser pour un rectangle dont (x0, y0) et (x1, y1) sont deux coins opposés du contour.
     */
    public static List<int[]> rectangleOutline(int x0, int y0, int x1, int y1) {
        int minX = Math.min(x0, x1);
        int maxX = Math.max(x0, x1);
        int minY = Math.min(y0, y1);
        int maxY = Math.max(y0, y1);
        List<int[]> cells = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            cells.add(new int[] {x, minY});
            if (maxY != minY) {
                cells.add(new int[] {x, maxY});
            }
        }
        for (int y = minY + 1; y < maxY; y++) {
            cells.add(new int[] {minX, y});
            if (maxX != minX) {
                cells.add(new int[] {maxX, y});
            }
        }
        return cells;
    }

    /** Prix des murs qui manquent pour tracer ce contour. */
    public double rectangleCost(int x0, int y0, int x1, int y1) {
        int missing = 0;
        for (int[] c : rectangleOutline(x0, y0, x1, y1)) {
            if (!zones.walls().isWall(c[0], c[1])) {
                missing++;
            }
        }
        return missing * WALL_COST;
    }

    /**
     * Construit une zone rectangulaire : achète les murs du contour (tout ou rien) et donne son type
     * à la zone ainsi fermée.
     *
     * @return la zone créée, ou null (contour trop petit pour avoir un intérieur, ou pas assez de
     *     points)
     */
    public Zone buildRectangleZone(int x0, int y0, int x1, int y1, ZoneType type) {
        if (Math.abs(x1 - x0) < 2 || Math.abs(y1 - y0) < 2) {
            return null;
        }
        if (!canAfford(rectangleCost(x0, y0, x1, y1))) {
            return null;
        }
        buyWalls(rectangleOutline(x0, y0, x1, y1));
        Zone z = zones.zoneAt(Math.min(x0, x1) + 1, Math.min(y0, y1) + 1);
        if (z == null) {
            LOG.warn("Contour ({}, {}) - ({}, {}) construit mais aucune zone fermée", x0, y0, x1, y1);
        } else {
            LOG.info("Zone {} construite : {} places, type {}", z.id(), z.capacity(), type);
        }
        if (z != null && type != null) {
            zones.assignType(z, type);
        }
        return z;
    }

    /** Avance le temps de jeu ; applique une période économique toutes les PERIOD_SECONDS. */
    public void advance(double dtSeconds) {
        accumulator += dtSeconds;
        while (accumulator >= PERIOD_SECONDS) {
            accumulator -= PERIOD_SECONDS;
            period();
        }
    }

    /**
     * Une période : chaque zone soigne ses occupants, produit et se fait payer.
     *
     * <p>Les zones de génération passent d'abord, pour que leur production paie les autres.
     *
     * <p>HYPOTHÈSE : si le joueur ne peut pas payer le coût d'une zone, elle ne soigne personne
     * pendant cette période et ne coûte rien. Les points ne descendent jamais sous 0.
     */
    public void period() {
        zones.refresh();
        lastIncome = 0;
        lastExpense = 0;
        List<Zone> ordered = new ArrayList<>(zones.zones());
        ordered.sort((a, b) -> rank(a.getType()) - rank(b.getType()));
        for (Zone z : ordered) {
            double income = 0;
            double expense = 0;
            List<ZoneOccupant> healed = new ArrayList<>();
            for (ZoneOccupant b : z.occupants()) {
                if (!benefits(z.getType(), b.color())) {
                    continue;
                }
                healed.add(b);
                if (z.getType() == ZoneType.RED_GENERATION) {
                    continue;
                }
                double generated = b.hp() / 2.0 * PRODUCTION_FACTOR;
                if (z.getType() == ZoneType.GENERATION) {
                    income += generated;
                }
                expense += generated / 2.0;
            }
            if (points + income - expense < 0) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug(
                            "Zone {} ({}) non payée : coût {} pour {} points, pas de soin",
                            z.id(),
                            z.getType(),
                            fmt(expense - income),
                            fmt(points));
                }
                continue;
            }
            points += income - expense;
            lastIncome += income;
            lastExpense += expense;
            for (ZoneOccupant b : healed) {
                b.heal(HEAL_PER_PERIOD);
            }
        }
        if (LOG.isTraceEnabled()) {
            LOG.trace("Période : +{} / -{}, {} points", fmt(lastIncome), fmt(lastExpense), fmt(points));
        }
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static int rank(ZoneType t) {
        return t == ZoneType.GENERATION ? 0 : 1;
    }

    /**
     * Qui profite d'une zone (soin, production, coût).
     *
     * <p>HYPOTHÈSE : une boule qui n'en profite pas (un bleu dans une zone jaune, par exemple) ne
     * coûte rien et ne produit rien. Les rouges ne profitent que des zones rouges.
     */
    public static boolean benefits(ZoneType type, BallColor color) {
        switch (type) {
            case GENERATION:
            case REGENERATION:
                return color == BallColor.BLUE || color == BallColor.GREEN;
            case YELLOW:
                return color == BallColor.YELLOW;
            case RED_GENERATION:
                return color == BallColor.RED;
            default:
                return false;
        }
    }
}
