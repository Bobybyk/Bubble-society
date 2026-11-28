package audio;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;
import simulation.zone.Zone;
import simulation.zone.ZoneType;

/**
 * Rend hors ligne la musique d'une partie simulée, sans fenêtre ni carte son, dans un fichier WAV.
 * La partie suit un scénario fixe pour entendre toutes les situations : bleues seules, zone de
 * génération, arrivée de rouges, siège et chute de murs, contre-attaque des jaunes.
 *
 * <p>Usage : {@code MusicDemo [fichier.wav] [secondes]}.
 */
public final class MusicDemo {
    private MusicDemo() {}

    public static void main(String[] args) throws IOException {
        Path out = Paths.get(args.length > 0 ? args[0] : "partie-simulee.wav");
        int seconds = args.length > 1 ? Integer.parseInt(args[1]) : 180;

        Simulation sim = new Simulation(7);
        MusicEvents events = new MusicEvents();
        sim.addListener(events);
        MusicEngine music = new MusicEngine(events);

        int framesPerTick = MusicEngine.SAMPLE_RATE / Simulation.TICKS_PER_SECOND;
        float[] buf = new float[framesPerTick * 2];
        long started = System.nanoTime();
        double peak = 0;
        Zone home = null;
        try (WavWriter wav = new WavWriter(out)) {
            for (int tick = 0; tick < seconds * Simulation.TICKS_PER_SECOND; tick++) {
                double t = tick / (double) Simulation.TICKS_PER_SECOND;
                if (tick % Simulation.TICKS_PER_SECOND == 0) {
                    home = script((int) t, sim, home);
                }
                sim.step();
                events.sample(sim);
                music.render(buf, framesPerTick);
                for (float v : buf) {
                    peak = Math.max(peak, Math.abs(v));
                }
                wav.write(buf, framesPerTick);
                if (tick % (5 * Simulation.TICKS_PER_SECOND) == 0) {
                    System.out.printf(
                            "%4.0f s  boules %3d  rouges %3d  jaunes %2d  intensité %.2f%n",
                            t,
                            sim.getBalls().size(),
                            sim.countAlive(Faction.RED),
                            sim.countAlive(Faction.YELLOW),
                            music.intensity());
                }
            }
        }
        double took = (System.nanoTime() - started) / 1e9;
        System.out.printf(
                "%s : %d s rendues en %.1f s (%.0f fois le temps réel), crête %.2f%n",
                out, seconds, took, seconds / took, peak);
    }

    /** Scénario de la partie, appelé une fois par seconde. */
    private static Zone script(int s, Simulation sim, Zone home) {
        switch (s) {
            case 20:
                // une zone de génération près du point d'apparition
                return sim.getEconomy().buildRectangleZone(55, 55, 60, 60, ZoneType.GENERATION);
            case 60:
                spawnGroup(sim, Faction.RED, 8, 100, -100);
                break;
            case 85:
                spawnGroup(sim, Faction.RED, 12, 140, -105);
                break;
            case 120:
                if (home != null) {
                    for (int i = 0; i < 8; i++) {
                        sim.spawnYellow(home, 90);
                    }
                }
                break;
            case 145:
                // les jaunes ont repris la main : la plupart des rouges tombent, le calme revient
                for (Ball b : new ArrayList<>(sim.getBalls())) {
                    if (b.getFaction() == Faction.RED && b.getId() % 5 != 0) {
                        sim.kill(b);
                    }
                }
                sim.setAutoSpawn(false);
                break;
            default:
                break;
        }
        return home;
    }

    private static void spawnGroup(Simulation sim, Faction f, int n, double x, double y) {
        for (int i = 0; i < n; i++) {
            sim.spawn(f, x + (i % 4) * 3, y - (i / 4) * 3, 60, 0, 1);
        }
    }
}
