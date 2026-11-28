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
 * Une boule de la simulation : état pur, sans rendu. Une conversion change sa faction mais garde la
 * même instance, donc la vue n'a jamais à rattacher un nouvel objet.
 */
public final class Ball {
    /** Demi-taille de la boîte de collision d'une boule, en unités du monde. */
    public static final double HALF_EXTENT = 1.0;

    private final int id;
    private Faction faction;
    private int hp;
    private final int will;
    private final double radius;

    double x;
    double y;
    private boolean alive = true;
    private int zoneId = -1;
    /** ticks restants avant la fin de la conversion, -1 si aucune conversion en cours */
    private int conversionTicksLeft = -1;

    // errance : vitesse courante et ticks restants dans la phase (mouvement ou pause)
    double vx;
    double vy;
    int wanderTicksLeft;
    private boolean moved;

    Ball(int id, Faction faction, int hp, int will, double radius, double x, double y) {
        this.id = id;
        this.faction = faction;
        this.hp = hp;
        this.will = will;
        this.radius = radius;
        this.x = x;
        this.y = y;
    }

    public int getId() {
        return id;
    }

    public Faction getFaction() {
        return faction;
    }

    public int getHp() {
        return hp;
    }

    public int getWill() {
        return will;
    }

    public double getRadius() {
        return radius;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public boolean isAlive() {
        return alive;
    }

    /** @return l'index de la zone où se trouve la boule, ou -1 */
    public int getZoneId() {
        return zoneId;
    }

    public boolean isInZone() {
        return zoneId >= 0;
    }

    public boolean isConverting() {
        return conversionTicksLeft >= 0;
    }

    /** @return true si la boule s'est déplacée au dernier tick */
    public boolean isMoving() {
        return moved;
    }

    // --- mutations réservées à la simulation ---

    void setZoneId(int zoneId) {
        this.zoneId = zoneId;
    }

    void decreaseHp() {
        if (hp > 0) {
            hp--;
        }
    }

    void kill() {
        alive = false;
        conversionTicksLeft = -1;
        vx = 0;
        vy = 0;
        moved = false;
    }

    void startConversion(int ticks) {
        conversionTicksLeft = ticks;
    }

    /** @return true si la conversion vient de se terminer */
    boolean tickConversion() {
        if (conversionTicksLeft < 0) {
            return false;
        }
        if (conversionTicksLeft == 0) {
            conversionTicksLeft = -1;
            return true;
        }
        conversionTicksLeft--;
        return false;
    }

    void convertTo(Faction target) {
        this.faction = target;
        this.conversionTicksLeft = -1;
    }

    void moveTo(double nx, double ny) {
        moved = nx != x || ny != y;
        x = nx;
        y = ny;
    }

    void shift(double dx, double dy) {
        x += dx;
        y += dy;
    }

    @Override
    public String toString() {
        return "Ball#" + id + "[" + faction + ", hp=" + hp + ", will=" + will + ", pos=(" + x + ", "
                + y + ")" + (alive ? "" : ", dead") + "]";
    }
}
