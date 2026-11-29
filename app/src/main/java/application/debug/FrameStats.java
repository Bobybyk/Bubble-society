package application.debug;

import application.log.Logs;
import java.util.Arrays;
import org.slf4j.Logger;

/**
 * Mesure du temps passé par image, activée par l'option {@code -Dsociety.perf=true}.
 *
 * <p>Toutes les 5 secondes, écrit dans le canal de logs perf le nombre d'images par seconde, la durée moyenne, le 95e
 * centile et le maximum d'une image, le nombre d'à-coups (images de plus de 33 ms) et le détail de
 * chaque section mesurée. Désactivée, chaque appel ne coûte qu'un test de booléen.
 */
public final class FrameStats {

    private static final Logger LOG = Logs.get("perf");

    public static final boolean ENABLED = Boolean.getBoolean("society.perf");

    /** sections mesurées dans une image */
    public static final int GROUND = 0;
    public static final int BALLS = 1;
    public static final int GUI = 2;
    public static final int LOCK = 3;
    public static final int SIM = 4;

    private static final String[] NAMES = {"sol", "boules", "gui", "verrou", "simulation"};
    private static final double REPORT_PERIOD = 5.0;
    private static final int CAPACITY = 20000;

    private static final double[] frames = new double[CAPACITY];
    private static int count;
    private static long lastFrame;
    private static long periodStart;
    private static final double[] sum = new double[NAMES.length];
    private static final double[] max = new double[NAMES.length];
    private static final int[] samples = new int[NAMES.length];

    private FrameStats() {}

    public static long now() {
        return ENABLED ? System.nanoTime() : 0;
    }

    /** Ajoute la durée écoulée depuis {@code start} à une section. */
    public static void add(int section, long start) {
        if (!ENABLED) {
            return;
        }
        double ms = (System.nanoTime() - start) / 1e6;
        synchronized (FrameStats.class) {
            sum[section] += ms;
            samples[section]++;
            max[section] = Math.max(max[section], ms);
        }
    }

    /** À appeler une fois par image, au début du rendu. */
    public static void frame() {
        if (!ENABLED) {
            return;
        }
        long t = System.nanoTime();
        synchronized (FrameStats.class) {
            if (lastFrame != 0 && count < CAPACITY) {
                frames[count++] = (t - lastFrame) / 1e6;
            } else if (lastFrame == 0) {
                periodStart = t;
            }
            lastFrame = t;
            double elapsed = (t - periodStart) / 1e9;
            if (elapsed >= REPORT_PERIOD && count > 0) {
                report(elapsed);
                periodStart = t;
            }
        }
    }

    private static void report(double elapsed) {
        double[] f = Arrays.copyOf(frames, count);
        Arrays.sort(f);
        double total = 0;
        int hitches = 0;
        for (double d : f) {
            total += d;
            if (d > 33.3) {
                hitches++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "%.0f img/s | image moy %.2f ms, p95 %.2f, max %.2f | à-coups >33ms : %d",
                count / elapsed, total / count, f[(int) (count * 0.95)], f[count - 1], hitches));
        for (int i = 0; i < NAMES.length; i++) {
            if (samples[i] > 0) {
                sb.append(String.format(
                        " | %s moy %.2f max %.2f", NAMES[i], sum[i] / samples[i], max[i]));
            }
        }
        LOG.info("{}", sb);
        count = 0;
        Arrays.fill(sum, 0);
        Arrays.fill(max, 0);
        Arrays.fill(samples, 0);
    }
}
