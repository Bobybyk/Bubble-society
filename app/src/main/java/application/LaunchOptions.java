package application;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Options de la ligne de commande.
 *
 * <p>Avec Gradle : {@code ./gradlew run --args="--console --log zone=debug"}. Les options qui
 * prennent une valeur s'écrivent {@code --option valeur} ou {@code --option=valeur}.
 */
public final class LaunchOptions {

    private boolean help;
    private boolean console;
    private boolean window = true;
    /** niveau commun à tous les canaux, ou null pour garder celui de logback.xml */
    private String logLevel;
    /** réglages canal=niveau, dans l'ordre où ils ont été donnés */
    private final List<String> logChannels = new ArrayList<>();
    private String logFile;
    private Boolean music;
    private String volume;
    private boolean perf;

    private LaunchOptions() {}

    /**
     * Lit les arguments.
     *
     * @throws IllegalArgumentException si une option est inconnue ou mal formée
     */
    public static LaunchOptions parse(String... args) {
        LaunchOptions o = new LaunchOptions();
        int verbosity = 0;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            String value = null;
            int eq = arg.indexOf('=');
            if (arg.startsWith("--") && eq > 0) {
                value = arg.substring(eq + 1);
                arg = arg.substring(0, eq);
            }
            switch (arg) {
                case "-h":
                case "--help":
                    o.help = true;
                    break;
                case "-c":
                case "--console":
                    o.console = true;
                    break;
                case "--no-window":
                    o.console = true;
                    o.window = false;
                    break;
                case "-v":
                case "--verbose":
                    verbosity = Math.max(verbosity, 0) + 1;
                    break;
                case "-vv":
                    verbosity = 2;
                    break;
                case "-q":
                case "--quiet":
                    verbosity = -1;
                    break;
                case "--log-level":
                    o.logLevel = value != null ? value : next(args, ++i, arg);
                    break;
                case "--log":
                    o.logChannels.add(value != null ? value : next(args, ++i, arg));
                    break;
                case "--log-file":
                    o.logFile = value != null ? value : next(args, ++i, arg);
                    break;
                case "--no-music":
                    o.music = false;
                    break;
                case "--volume":
                    o.volume = value != null ? value : next(args, ++i, arg);
                    checkVolume(o.volume);
                    break;
                case "--perf":
                    o.perf = true;
                    break;
                default:
                    throw new IllegalArgumentException("option inconnue : " + args[i]);
            }
        }
        if (o.logLevel == null) {
            if (verbosity < 0) {
                o.logLevel = "error";
            } else if (verbosity == 1) {
                o.logLevel = "debug";
            } else if (verbosity >= 2) {
                o.logLevel = "trace";
            }
        }
        return o;
    }

    private static String next(String[] args, int i, String option) {
        if (i >= args.length || args[i].startsWith("-")) {
            throw new IllegalArgumentException("il manque la valeur de " + option);
        }
        return args[i];
    }

    private static void checkVolume(String v) {
        try {
            float f = Float.parseFloat(v);
            if (f < 0 || f > 1) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("volume entre 0 et 1 attendu : " + v);
        }
    }

    /**
     * Reporte les options de jeu dans les propriétés système lues par le reste du programme
     * (society.music, society.volume, society.perf). Une propriété déjà donnée avec -D est gardée si
     * l'option correspondante est absente.
     */
    public void exportSystemProperties() {
        if (music != null) {
            System.setProperty("society.music", music.toString());
        }
        if (volume != null) {
            System.setProperty("society.volume", volume);
        }
        if (perf) {
            System.setProperty("society.perf", "true");
        }
    }

    public static String usage() {
        return String.join(
                System.lineSeparator(),
                "Usage : society [options]",
                "",
                "Lance le jeu. Sans option, la fenêtre s'ouvre directement et les logs s'affichent",
                "dans le terminal au niveau INFO.",
                "",
                "Lancement :",
                "  -c, --console           ouvre aussi la console de debug dans le terminal",
                "      --no-window         console seule : la partie se lance avec la commande run",
                "  -h, --help              affiche cette aide",
                "",
                "Logs (niveaux : error, warn, info, debug, trace, off) :",
                "  -v, --verbose           tout en debug (-vv : tout en trace)",
                "  -q, --quiet             seulement les erreurs",
                "      --log-level <niv>   niveau de tous les canaux",
                "      --log <canal=niv>   niveau d'un canal, répétable ou séparé par des virgules",
                "                          ex. --log zone=debug,behavior=trace",
                "      --log-file <fich>   écrit aussi les logs dans ce fichier",
                "  Canaux : " + String.join(", ", application.log.Logs.channels().keySet()),
                "",
                "Jeu :",
                "      --no-music          coupe la musique",
                "      --volume <0..1>     volume de la musique (0.8 par défaut)",
                "      --perf              mesure le temps passé par image",
                "",
                "Avec Gradle : ./gradlew run --args=\"-v --no-music\" ; ./gradlew console pour la console.",
                "",
                "Propriétés équivalentes, pour -D ou JAVA_OPTS : society.log=<canal=niv,...>,",
                "society.log.file, society.music, society.volume, society.perf.",
                "");
    }

    public boolean help() {
        return help;
    }

    public boolean console() {
        return console;
    }

    public boolean window() {
        return window;
    }

    public String logLevel() {
        return logLevel;
    }

    public List<String> logChannels() {
        return Collections.unmodifiableList(logChannels);
    }

    public String logFile() {
        return logFile;
    }
}
