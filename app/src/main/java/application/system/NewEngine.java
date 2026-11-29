package application.system;

import static org.lwjgl.glfw.GLFW.*;

import application.log.Logs;
import io.NewWindow;
import io.Timer;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFWVidMode;
import org.slf4j.Logger;
import render.Camera;
import audio.MusicEvents;
import simulation.Simulation;
import world.World;

public class NewEngine extends Thread {

    private static final Logger LOG = Logs.get("simulation");
    private static final Logger PERF = Logs.get("perf");
    private static final Logger INPUT = Logs.get("input");

    /** moteur de la partie en cours, ou null : lu par les commandes de la console */
    private static volatile NewEngine current;

    /** état du jeu, en Java pur, avancé par pas fixes sur ce thread */
    private Simulation simulation;
    /** contient les éléments de position et projection de la caméra */
    private Camera camera;
    /** contient les règles du jeu et s'assure de leur respect */
    private World world;
    /** contient les éléments de rendu global */
    private NewWindow window;
    /** s'occupe de la partie système du rendu */
    private GLFWVidMode vid;

    /** nombre de frames par seconde */
    private double frameCap;
    /** compte le nombre de frames passées jusqu'à frameCap */
    private double FrameTime;
    /** première valeur de temps */
    private double time;
    /** deuxième valeur de temps */
    private double time2;
    /** temps écoulé entre time et time2 pour déterminer le nombre de frames à rendre */
    private double passed;
    /** temps non processé */
    private double unprocessed;
    /** nombre de frames rendues */
    private int frames;
    /** compteurs lus par la musique, ou null sans musique */
    private volatile MusicEvents music;

    public NewEngine(World w, Camera c, GLFWVidMode v, NewWindow win, Simulation s) {

        world = w;
        camera = c;
        vid = v;
        simulation = s;
        window = win;
        setName("game-engine");
        setDaemon(true);
    }

    @Override
    public void run() {

        current = this;
        LOG.debug("Moteur démarré : {} pas de simulation par seconde", Simulation.TICKS_PER_SECOND);
        // un pas de simulation par frame logique : 60 par seconde
        frameCap = Simulation.TICK;

        FrameTime = 0;
        frames = 0;

        time = Timer.getTime();

        unprocessed = 0;

        while (!window.shouldClose()) {
            time2 = Timer.getTime();
            passed = time2 - time;
            unprocessed += passed;
            FrameTime += passed;
            time = time2;

            // frame qui n'ont pas à être rendues
            while (unprocessed >= frameCap) {

                unprocessed -= frameCap;

                if (window.getInput().isKeyReleased(GLFW_KEY_ESCAPE)) {
                    glfwSetWindowShouldClose(window.getHandle(), true);
                }
                if (window.getInput().isKeyReleased(GLFW_KEY_F10)) {
                    if (world.getEntityDisplay() != null) {
                        world.getEntityDisplay().changeCameraMod();
                        INPUT.debug("F10 : mode de caméra changé");
                    }
                }

                // mise à jour de la mosition de la souris
                if (window.getMousePosition()[0] <= 15) {
                    camera.getPosition().sub(new Vector3f(-5, 0, 0));
                }
                if (window.getMousePosition()[1] <= 15) {
                    camera.getPosition().sub(new Vector3f(0, 5, 0));
                }
                if (window.getMousePosition()[0] >= window.getWidth() - 15
                        && window.getMousePosition()[0] <= window.getWidth() + 15) {
                    camera.getPosition().sub(new Vector3f(5, 0, 0));
                }
                if (window.getMousePosition()[1] >= window.getHeight() - 15
                        && window.getMousePosition()[1] <= window.getHeight() + 15) {
                    camera.getPosition().sub(new Vector3f(0, -5, 0));
                }
                // bloque le déplacement de la caméra
                // world.update((float)frameCap, window, camera);
                synchronized (simulation) {
                    simulation.step();
                    frames++;
                    MusicEvents m = music;
                    if (m != null) {
                        m.sample(simulation);
                    }
                    world.correctMapSize(window);
                }
                world.correctCamera(camera, window);

                if (FrameTime >= 1.0) {
                    FrameTime = 0;
                    // 60 attendus : moins, la simulation n'arrive pas à suivre
                    if (frames < Simulation.TICKS_PER_SECOND - 5) {
                        PERF.debug("Simulation en retard : {} pas dans la dernière seconde", frames);
                    } else {
                        PERF.trace("{} pas de simulation par seconde", frames);
                    }
                    frames = 0;
                }
            }

            // laisse respirer le processeur jusqu'au prochain pas
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                break;
            }
        }
        current = null;
        LOG.debug("Moteur arrêté après {} pas", simulation.getTick());
    }

    /** Branche la musique : l'ambiance est relevée après chaque pas de simulation. */
    public void setMusic(MusicEvents music) {
        this.music = music;
    }

    /** Simulation de la partie en cours, ou null si aucune n'est lancée. */
    public static Simulation currentSimulation() {
        NewEngine e = current;
        return e != null ? e.simulation : null;
    }

    public Simulation getSimulation() {
        return simulation;
    }
}
