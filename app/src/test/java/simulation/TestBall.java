package simulation;

import simulation.zone.BallColor;
import simulation.zone.ZoneOccupant;

public class TestBall implements ZoneOccupant {
    public int hp;
    public final int maxHp;
    public final BallColor color;

    public TestBall(BallColor color, int hp) {
        this.color = color;
        this.hp = hp;
        this.maxHp = 100;
    }

    @Override
    public int hp() {
        return hp;
    }

    @Override
    public int maxHp() {
        return maxHp;
    }

    @Override
    public BallColor color() {
        return color;
    }

    @Override
    public void heal(int amount) {
        hp = Math.min(maxHp, hp + amount);
    }
}
