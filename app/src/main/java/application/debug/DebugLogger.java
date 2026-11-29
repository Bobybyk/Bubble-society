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
package application.debug;

import application.log.Logs;
import org.slf4j.Logger;
import org.slf4j.event.Level;

/**
 * Ancienne interface de debug, gardée pour le code qui l'appelle encore : chaque type renvoie
 * maintenant vers un canal de logs (voir {@link Logs}).
 *
 * <p>Pour du nouveau code, écrire directement avec SLF4J : {@code Logs.get("zone").debug(...)}.
 */
public final class DebugLogger {

    /** dernier message de chaque type, pour ne pas répéter un message identique à chaque pas */
    private static final String[] previous = new String[DebugType.MOUSE + 2];

    private DebugLogger() {}

    /** @return true si les messages de ce type s'affichent */
    public static boolean enabled(int debugType) {
        return logger(debugType).isEnabledForLevel(level(debugType));
    }

    /** Affiche le message si son canal le permet, sauf s'il répète le précédent du même type. */
    public static void print(int debugType, String str) {
        if (!enabled(debugType)) {
            return;
        }
        int slot = debugType + 1;
        synchronized (previous) {
            if (str.equals(previous[slot])) {
                return;
            }
            previous[slot] = str;
        }
        logger(debugType).atLevel(level(debugType)).log(str);
    }

    private static Logger logger(int t) {
        if (t == DebugType.UI) {
            return Logs.get("ui");
        } else if (t == DebugType.UIEXT || t == DebugType.MOUSE) {
            return Logs.get("input");
        } else if (t == DebugType.SYS) {
            return Logs.get("perf");
        } else if (t == DebugType.ENTITIES) {
            return Logs.get("simulation");
        } else if (t == DebugType.RESIZE) {
            return Logs.get("render");
        } else if (t == DebugType.ZONE) {
            return Logs.get("zone");
        }
        return Logs.get("app");
    }

    /** ce qui revient à chaque pas descend en TRACE, le reste en DEBUG */
    private static Level level(int t) {
        if (t == DebugType.ERROR) {
            return Level.ERROR;
        }
        if (t == DebugType.UIEXT || t == DebugType.ENTITIES || t == DebugType.RESIZE) {
            return Level.TRACE;
        }
        return Level.DEBUG;
    }
}
