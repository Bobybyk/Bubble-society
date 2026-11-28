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

/**
 * Zone rectangulaire en coordonnées du monde (y négatif vers le bas). Les bornes sont les centres
 * des murs : une boule est dans la zone si elle est strictement entre eux.
 */
public final class RectZone {
    private final double minX;
    private final double maxX;
    private final double minY;
    private final double maxY;

    public RectZone(double x1, double x2, double y1, double y2) {
        this.minX = Math.min(x1, x2);
        this.maxX = Math.max(x1, x2);
        this.minY = Math.min(y1, y2);
        this.maxY = Math.max(y1, y2);
    }

    /** Construit la zone qui englobe des murs donnés en coordonnées de tuiles (tx, ty). */
    public static RectZone fromTiles(int minTx, int maxTx, int minTy, int maxTy) {
        return new RectZone(minTx * 2, maxTx * 2, -minTy * 2, -maxTy * 2);
    }

    public boolean contains(double x, double y) {
        return x > minX && x < maxX && y > minY && y < maxY;
    }

    public double getMinX() {
        return minX;
    }

    public double getMaxX() {
        return maxX;
    }

    public double getMinY() {
        return minY;
    }

    public double getMaxY() {
        return maxY;
    }

    @Override
    public String toString() {
        return "RectZone[x=" + minX + ".." + maxX + ", y=" + minY + ".." + maxY + "]";
    }
}
