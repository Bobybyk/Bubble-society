package audio;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import org.junit.jupiter.api.Test;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;

class MusicEngineTest {

    private static final int BLOCK = 1024;

    private static double renderPeak(MusicEngine engine, double seconds) {
        float[] buf = new float[BLOCK * 2];
        double peak = 0;
        int blocks = (int) (seconds * MusicEngine.SAMPLE_RATE / BLOCK);
        for (int b = 0; b < blocks; b++) {
            engine.render(buf, BLOCK);
            for (float v : buf) {
                assertTrue(Float.isFinite(v));
                peak = Math.max(peak, Math.abs(v));
            }
        }
        return peak;
    }

    @Test
    void emptyWorldPlaysQuietBoundedPad() {
        MusicEngine engine = new MusicEngine(new MusicEvents());
        double peak = renderPeak(engine, 6);
        assertTrue(peak > 0.01, "la nappe doit jouer même sans boule");
        assertTrue(peak <= 1.0);
        assertTrue(engine.intensity() < 0.1);
    }

    @Test
    void fightsRaiseIntensityThenCalmLetsItFall() {
        Simulation sim = new Simulation(1);
        sim.setAutoSpawn(false);
        Ball red = sim.spawn(Faction.RED, 0, 0, 60, 0, 1);
        for (int i = 0; i < 30; i++) {
            sim.spawn(Faction.RED, i * 3, -10, 60, 0, 1);
        }
        MusicEvents events = new MusicEvents();
        events.sample(sim);
        MusicEngine engine = new MusicEngine(events);
        for (int s = 0; s < 10; s++) {
            for (int k = 0; k < 8; k++) {
                events.onHit(red, red, 6);
            }
            events.onWallHit(red, 0, 0, 6, false);
            renderPeak(engine, 1);
        }
        double hot = engine.intensity();
        assertTrue(hot > 0.6, "intensité après dix secondes de combat : " + hot);

        for (Ball b : new java.util.ArrayList<>(sim.getBalls())) {
            sim.kill(b);
        }
        events.sample(sim);
        renderPeak(engine, 30);
        assertTrue(engine.intensity() < hot - 0.3, "le calme doit faire redescendre la musique");
    }

    @Test
    void renderDoesNotAllocate() {
        com.sun.management.ThreadMXBean mx =
                (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        MusicEvents events = new MusicEvents();
        MusicEngine engine = new MusicEngine(events);
        float[] buf = new float[BLOCK * 2];
        Simulation sim = new Simulation(2);
        Ball red = sim.spawn(Faction.RED, 0, 0, 60, 0, 1);
        for (int i = 0; i < 200; i++) {
            engine.render(buf, BLOCK);
        }
        long tid = Thread.currentThread().threadId();
        long before = mx.getThreadAllocatedBytes(tid);
        for (int i = 0; i < 400; i++) {
            events.onHit(red, red, 5);
            events.onConverted(red, Faction.BLUE);
            events.onWallHit(red, 0, 0, 5, i % 50 == 0);
            engine.render(buf, BLOCK);
        }
        long allocated = mx.getThreadAllocatedBytes(tid) - before;
        assertTrue(allocated < 4096, "octets alloués pendant le rendu : " + allocated);
    }
}
