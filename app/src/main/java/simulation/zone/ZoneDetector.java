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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Trouve les zones fermées : les régions de tuiles libres qu'on ne peut pas quitter sans traverser
 * un mur.
 *
 * <p>HYPOTHÈSE : les boules se déplacent en 4-connexité pour l'étanchéité. Deux murs qui ne se
 * touchent que par un coin suffisent donc à fermer (un mur d'escalier en diagonale est étanche), et
 * les murs d'angle d'un rectangle ne sont pas nécessaires.
 *
 * <p>Méthode : on regroupe les murs en paquets connexes (8-connexité), puis pour chaque paquet on
 * remplit les tuiles libres de sa boîte englobante élargie d'une tuile. Une région qui n'atteint
 * pas le bord de la boîte est fermée. La carte étant infinie, on ne parcourt que ces boîtes.
 */
public final class ZoneDetector {

    private static final int[][] DIRS4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private ZoneDetector() {}

    /** Une région fermée : tuiles intérieures et murs qui la bordent. */
    public static final class Region {
        public final Set<Long> interior;
        public final Set<Long> border;

        Region(Set<Long> interior, Set<Long> border) {
            this.interior = interior;
            this.border = border;
        }
    }

    public static List<Region> detect(WallGrid walls) {
        List<Region> regions = new ArrayList<>();
        Set<Long> seenInterior = new HashSet<>();
        for (Set<Long> cluster : wallClusters(walls)) {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            for (long c : cluster) {
                minX = Math.min(minX, Cell.x(c));
                maxX = Math.max(maxX, Cell.x(c));
                minY = Math.min(minY, Cell.y(c));
                maxY = Math.max(maxY, Cell.y(c));
            }
            minX--;
            minY--;
            maxX++;
            maxY++;
            Set<Long> visited = new HashSet<>();
            for (int y = minY; y <= maxY; y++) {
                for (int x = minX; x <= maxX; x++) {
                    long start = Cell.of(x, y);
                    if (walls.isWall(start) || visited.contains(start) || seenInterior.contains(start)) {
                        continue;
                    }
                    Region r = fill(walls, start, minX, minY, maxX, maxY, visited);
                    if (r != null) {
                        seenInterior.addAll(r.interior);
                        regions.add(r);
                    }
                }
            }
        }
        return regions;
    }

    /** Remplit depuis start ; null si la région touche le bord de la boîte (donc ouverte). */
    private static Region fill(
            WallGrid walls, long start, int minX, int minY, int maxX, int maxY, Set<Long> visited) {
        Set<Long> interior = new HashSet<>();
        Set<Long> border = new HashSet<>();
        boolean open = false;
        ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            long c = queue.poll();
            int x = Cell.x(c);
            int y = Cell.y(c);
            if (x == minX || x == maxX || y == minY || y == maxY) {
                open = true;
            }
            interior.add(c);
            for (int[] d : DIRS4) {
                int nx = x + d[0];
                int ny = y + d[1];
                if (nx < minX || nx > maxX || ny < minY || ny > maxY) {
                    continue;
                }
                long n = Cell.of(nx, ny);
                if (walls.isWall(n)) {
                    border.add(n);
                } else if (visited.add(n)) {
                    queue.add(n);
                }
            }
        }
        return open ? null : new Region(interior, border);
    }

    private static List<Set<Long>> wallClusters(WallGrid walls) {
        List<Set<Long>> clusters = new ArrayList<>();
        Set<Long> done = new HashSet<>();
        for (long w : walls.cells()) {
            if (!done.add(w)) {
                continue;
            }
            Set<Long> cluster = new HashSet<>();
            ArrayDeque<Long> queue = new ArrayDeque<>();
            queue.add(w);
            while (!queue.isEmpty()) {
                long c = queue.poll();
                cluster.add(c);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        long n = Cell.of(Cell.x(c) + dx, Cell.y(c) + dy);
                        if (walls.isWall(n) && done.add(n)) {
                            queue.add(n);
                        }
                    }
                }
            }
            clusters.add(cluster);
        }
        return clusters;
    }
}
