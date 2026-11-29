package application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import application.log.Logs;
import ch.qos.logback.classic.Level;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LaunchOptionsTest {

    @AfterEach
    void resetLevels() {
        Logs.setLevel("all", Level.WARN);
    }

    @Test
    void sansOptionLaFenetreSOuvreSansConsole() {
        LaunchOptions o = LaunchOptions.parse();
        assertTrue(o.window());
        assertFalse(o.console());
        assertNull(o.logLevel());
    }

    @Test
    void consoleSeule() {
        LaunchOptions o = LaunchOptions.parse("--no-window");
        assertFalse(o.window());
        assertTrue(o.console());
    }

    @Test
    void niveauxDeLogs() {
        assertEquals("debug", LaunchOptions.parse("-v").logLevel());
        assertEquals("trace", LaunchOptions.parse("-v", "-v").logLevel());
        assertEquals("trace", LaunchOptions.parse("-vv").logLevel());
        assertEquals("error", LaunchOptions.parse("--quiet").logLevel());
        // --log-level a le dernier mot sur -v
        assertEquals("info", LaunchOptions.parse("-v", "--log-level", "info").logLevel());
        assertEquals("warn", LaunchOptions.parse("--log-level=warn").logLevel());
    }

    @Test
    void canauxRepetables() {
        LaunchOptions o = LaunchOptions.parse("--log", "zone=debug", "--log=audio=trace,ui=info");
        assertEquals(List.of("zone=debug", "audio=trace,ui=info"), o.logChannels());
    }

    @Test
    void erreursDeSaisie() {
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--inconnue"));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--log-level"));
        assertThrows(IllegalArgumentException.class, () -> LaunchOptions.parse("--volume", "2"));
    }

    @Test
    void appliqueLesNiveauxParCanal() {
        Logs.setLevel("all", Level.INFO);
        Logs.apply("zone=debug, audio=trace");
        assertEquals(Level.DEBUG, Logs.effectiveLevel("zone"));
        assertEquals(Level.TRACE, Logs.effectiveLevel("audio"));
        assertEquals(Level.INFO, Logs.effectiveLevel("render"));
        assertTrue(Logs.get("zone").isDebugEnabled());
        assertFalse(Logs.get("render").isDebugEnabled());

        // « all » remet tous les canaux au même niveau
        Logs.apply("warn");
        assertEquals(Level.WARN, Logs.effectiveLevel("zone"));
        assertFalse(Logs.hasOwnLevel("zone"));
    }

    @Test
    void refuseCanalOuNiveauInconnu() {
        assertThrows(IllegalArgumentException.class, () -> Logs.apply("zones=debug"));
        assertThrows(IllegalArgumentException.class, () -> Logs.apply("zone=bavard"));
    }
}
