package application;

import application.log.Logs;
import application.shell.Console;
import io.NewWindow;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.slf4j.Logger;

/**
 * Lance les parties sur le thread principal (celui qu'OpenGL et GLFW préfèrent) et, si on la
 * demande, la console de debug à côté.
 *
 * <p>Sans console, le programme s'arrête quand on ferme la fenêtre. Avec la console, il attend la
 * commande {@code run} pour relancer une partie ou {@code quit} pour s'arrêter.
 */
public final class Launcher {

    private static final Logger LOG = Logs.get("app");

    private enum Request {
        RUN,
        QUIT
    }

    private final LaunchOptions options;
    private final BlockingQueue<Request> requests = new LinkedBlockingQueue<>();
    private volatile boolean playing;
    private volatile boolean consoleOpen;

    public Launcher(LaunchOptions options) {
        this.options = options;
    }

    /**
     * Boucle principale.
     *
     * @return le code de sortie du programme : 0, ou 1 si la dernière partie s'est arrêtée sur une
     *     erreur
     */
    public int run() {
        if ("false".equals(System.getProperty("society.music"))) {
            LOG.info("Musique coupée");
        }
        if (Boolean.getBoolean("society.perf")) {
            LOG.info("Mesure de performance activée");
        }
        if (options.console()) {
            consoleOpen = true;
            new Console(this).start();
        }
        if (options.window()) {
            requests.add(Request.RUN);
        } else {
            LOG.info("Console seule : tapez run pour lancer une partie, help pour l'aide");
        }
        int exitCode = 0;
        try {
            while (true) {
                if (requests.take() == Request.QUIT) {
                    break;
                }
                exitCode = playOnce() ? 0 : 1;
                if (!consoleOpen) {
                    break;
                }
                requests.remove(Request.RUN); // un run tapé pendant la partie ne relance rien
                LOG.info("Fenêtre fermée : run pour relancer une partie, quit pour quitter");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        LOG.info("Arrêt du jeu");
        return exitCode;
    }

    /** Demande une nouvelle partie. @return false si une partie est déjà en cours. */
    public boolean requestRun() {
        if (playing) {
            return false;
        }
        requests.add(Request.RUN);
        return true;
    }

    /** Arrête le programme ; une partie en cours est fermée avec lui. */
    public void requestQuit() {
        if (playing) {
            LOG.info("Arrêt demandé pendant la partie");
            System.exit(0);
        }
        requests.add(Request.QUIT);
    }

    /** La console ne lit plus rien (fin de l'entrée standard) : on s'arrête après la partie. */
    public void consoleClosed() {
        consoleOpen = false;
        if (!playing) {
            requests.add(Request.QUIT);
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    /** Une partie, de l'ouverture à la fermeture de la fenêtre. @return false sur erreur. */
    private boolean playOnce() {
        playing = true;
        long start = System.nanoTime();
        LOG.info("Ouverture de la fenêtre de jeu");
        try {
            // le constructeur garde la main jusqu'à la fermeture de la fenêtre
            new NewWindow("Society");
            LOG.info("Partie terminée après {}", duration(System.nanoTime() - start));
            return true;
        } catch (Throwable t) {
            LOG.error("La partie s'est arrêtée sur une erreur", t);
            return false;
        } finally {
            playing = false;
        }
    }

    private static String duration(long nanos) {
        long s = nanos / 1_000_000_000L;
        return s < 60 ? s + " s" : (s / 60) + " min " + (s % 60) + " s";
    }
}
