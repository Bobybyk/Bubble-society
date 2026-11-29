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
package simulation.zone;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tient la liste des zones à jour quand des murs sont posés ou détruits.
 *
 * <p>Quand les murs changent, les zones sont recalculées. Une nouvelle zone reprend le type et les
 * occupants (dans la limite de sa capacité) de l'ancienne zone avec laquelle elle partage le plus
 * de tuiles.
 */
public class ZoneManager {

    private static final Logger LOG = LoggerFactory.getLogger("society.zone");

    /** HYPOTHÈSE : type d'une zone tout juste fermée. */
    public static final ZoneType DEFAULT_TYPE = ZoneType.GENERATION;

    private final WallGrid walls;
    private List<Zone> zones = new ArrayList<>();
    private int knownVersion = -1;
    private int nextId = 0;

    public ZoneManager(WallGrid walls) {
        this.walls = walls;
        refresh();
    }

    public WallGrid walls() {
        return walls;
    }

    /** Recalcule si des murs ont changé depuis le dernier appel. À appeler à chaque tick. */
    public boolean refresh() {
        if (walls.version() == knownVersion) {
            return false;
        }
        knownVersion = walls.version();
        List<Zone> old = zones;
        Set<Zone> inherited = new HashSet<>();
        List<Zone> fresh = new ArrayList<>();
        for (ZoneDetector.Region r : ZoneDetector.detect(walls)) {
            Zone parent = bestOverlap(old, r.interior);
            ZoneType type = parent != null ? parent.getType() : DEFAULT_TYPE;
            boolean firstHeir = parent != null && inherited.add(parent);
            int id = firstHeir ? parent.id() : nextId++;
            Zone z = new Zone(id, r.interior, r.border, walls, type);
            if (firstHeir) {
                z.restoreOccupants(parent.occupants());
            }
            fresh.add(z);
        }
        if (LOG.isDebugEnabled()) {
            logChanges(old, fresh);
        }
        zones = fresh;
        return true;
    }

    /** Zones apparues, disparues ou redessinées après un changement de murs. */
    private static void logChanges(List<Zone> old, List<Zone> fresh) {
        Set<Integer> before = new HashSet<>();
        for (Zone z : old) {
            before.add(z.id());
        }
        for (Zone z : fresh) {
            if (!before.remove(z.id())) {
                LOG.debug(
                        "Zone {} fermée : {} tuiles, {} places, type {}",
                        z.id(),
                        z.size(),
                        z.capacity(),
                        z.getType());
            }
        }
        for (int id : before) {
            LOG.debug("Zone {} ouverte ou détruite", id);
        }
    }

    private static Zone bestOverlap(List<Zone> candidates, Set<Long> interior) {
        Zone best = null;
        int bestCount = 0;
        for (Zone z : candidates) {
            int n = 0;
            for (long c : interior) {
                if (z.interiorCells().contains(c)) {
                    n++;
                }
            }
            if (n > bestCount) {
                bestCount = n;
                best = z;
            }
        }
        return best;
    }

    public List<Zone> zones() {
        return Collections.unmodifiableList(zones);
    }

    /** Zone qui contient la tuile, ou null. */
    public Zone zoneAt(int x, int y) {
        for (Zone z : zones) {
            if (z.contains(x, y)) {
                return z;
            }
        }
        return null;
    }

    /** Zone dans laquelle se trouve une boule, ou null. */
    public Zone zoneOf(ZoneOccupant ball) {
        for (Zone z : zones) {
            if (z.occupants().contains(ball)) {
                return z;
            }
        }
        return null;
    }

    /**
     * Choix du joueur : génération, régénération ou jaune.
     *
     * <p>HYPOTHÈSE : le joueur ne peut ni assigner RED_GENERATION ni reprendre une zone rouge ; il
     * doit la faire détruire (par les jaunes) puis reconstruire.
     *
     * @return false si le changement est refusé.
     */
    public boolean assignType(Zone zone, ZoneType type) {
        if (type == ZoneType.RED_GENERATION || zone.getType() == ZoneType.RED_GENERATION) {
            LOG.debug("Zone {} : passage en {} refusé (zone rouge)", zone.id(), type);
            return false;
        }
        if (zone.getType() != type) {
            LOG.info("Zone {} : {} -> {}", zone.id(), zone.getType(), type);
        }
        zone.setType(type);
        return true;
    }
}
