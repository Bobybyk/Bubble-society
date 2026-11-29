package application.log;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.core.FileAppender;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.LoggerFactory;

/**
 * Canaux de logs du jeu et réglage de leurs niveaux.
 *
 * <p>Chaque classe écrit avec SLF4J dans un canal nommé {@code society.<canal>}, par exemple
 * {@code LoggerFactory.getLogger("society.zone")}. L'affichage est fait par Logback (voir {@code
 * logback.xml}) : un message s'affiche si son niveau est au moins celui de son canal. Les niveaux,
 * du plus grave au plus bavard : ERROR, WARN, INFO, DEBUG, TRACE (OFF coupe tout).
 *
 * <p>Par défaut tout est en INFO : le lancement, les erreurs et les grands événements de la partie.
 * DEBUG détaille chaque action (achat d'un mur, mort d'une boule...), TRACE descend jusqu'à ce qui
 * se passe à chaque pas (changements d'état des boules, coups, position de la souris).
 */
public final class Logs {

    /** préfixe commun à tous les canaux du jeu */
    public static final String ROOT = "society";

    private static final Map<String, String> CHANNELS = new LinkedHashMap<>();

    static {
        CHANNELS.put("app", "lancement, options, système, console");
        CHANNELS.put("simulation", "apparitions, morts, conversions, fin de partie");
        CHANNELS.put("behavior", "décisions des boules (états, cibles, coups)");
        CHANNELS.put("zone", "zones fermées détectées, types de zone");
        CHANNELS.put("economy", "points, achats, ventes, bilan de chaque période");
        CHANNELS.put("render", "fenêtre, OpenGL, shaders, textures, zoom");
        CHANNELS.put("input", "souris, clavier, caméra");
        CHANNELS.put("ui", "interface du joueur : outils, messages affichés");
        CHANNELS.put("audio", "musique générative, périphérique OpenAL");
        CHANNELS.put("perf", "images par seconde, mesures de performance");
    }

    private Logs() {}

    /** Canaux connus, avec ce qu'ils racontent. */
    public static Map<String, String> channels() {
        return Collections.unmodifiableMap(CHANNELS);
    }

    /** Logger SLF4J d'un canal, par exemple {@code Logs.get("zone")}. */
    public static org.slf4j.Logger get(String channel) {
        return LoggerFactory.getLogger(ROOT + "." + channel);
    }

    /**
     * Lit un niveau : error, warn, info, debug, trace ou off (sans tenir compte de la casse).
     *
     * @throws IllegalArgumentException si le niveau n'existe pas
     */
    public static Level parseLevel(String text) {
        String t = text.trim().toUpperCase(Locale.ROOT);
        switch (t) {
            case "ERROR":
            case "WARN":
            case "INFO":
            case "DEBUG":
            case "TRACE":
            case "OFF":
                return Level.toLevel(t);
            case "WARNING":
                return Level.WARN;
            default:
                throw new IllegalArgumentException(
                        "niveau de log inconnu : " + text + " (error, warn, info, debug, trace, off)");
        }
    }

    /**
     * Donne un niveau à un canal, ou à tous avec {@code all}. Régler {@code all} efface les
     * réglages propres à chaque canal.
     *
     * @throws IllegalArgumentException si le canal n'existe pas
     */
    public static void setLevel(String channel, Level level) {
        String c = channel.trim().toLowerCase(Locale.ROOT);
        if (c.equals("all") || c.equals("*")) {
            logger(ROOT).setLevel(level);
            for (String name : CHANNELS.keySet()) {
                logger(ROOT + "." + name).setLevel(null);
            }
            return;
        }
        if (!CHANNELS.containsKey(c)) {
            throw new IllegalArgumentException(
                    "canal de log inconnu : " + channel + " (" + String.join(", ", CHANNELS.keySet()) + ", all)");
        }
        logger(ROOT + "." + c).setLevel(level);
    }

    /**
     * Applique une liste {@code canal=niveau} séparée par des virgules, par exemple {@code
     * zone=debug,audio=trace}. Un niveau seul ({@code debug}) vaut pour tous les canaux.
     */
    public static void apply(String spec) {
        for (String part : spec.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) {
                continue;
            }
            int eq = p.indexOf('=');
            if (eq < 0) {
                setLevel("all", parseLevel(p));
            } else {
                setLevel(p.substring(0, eq), parseLevel(p.substring(eq + 1)));
            }
        }
    }

    /** Niveau effectif d'un canal (le sien, ou celui hérité de {@code society}). */
    public static Level effectiveLevel(String channel) {
        return logger(ROOT + "." + channel).getEffectiveLevel();
    }

    /** Niveau commun à tous les canaux qui n'ont pas de réglage propre. */
    public static Level rootLevel() {
        return logger(ROOT).getEffectiveLevel();
    }

    /** true si le canal a un niveau à lui, différent du niveau commun. */
    public static boolean hasOwnLevel(String channel) {
        return logger(ROOT + "." + channel).getLevel() != null;
    }

    /** Écrit aussi les logs dans un fichier (ajoutés à la fin), avec la date et le thread. */
    public static void addFile(String path) {
        LoggerContext ctx = context();
        PatternLayoutEncoder encoder = new PatternLayoutEncoder();
        encoder.setContext(ctx);
        encoder.setPattern("%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level %-10logger{0} [%thread] %msg%n");
        encoder.start();
        FileAppender<ch.qos.logback.classic.spi.ILoggingEvent> file = new FileAppender<>();
        file.setContext(ctx);
        file.setName("FILE");
        file.setFile(path);
        file.setAppend(true);
        file.setEncoder(encoder);
        file.start();
        logger(org.slf4j.Logger.ROOT_LOGGER_NAME).addAppender(file);
    }

    private static Logger logger(String name) {
        return context().getLogger(name);
    }

    private static LoggerContext context() {
        return (LoggerContext) LoggerFactory.getILoggerFactory();
    }
}
