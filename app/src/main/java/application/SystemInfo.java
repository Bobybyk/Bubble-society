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
package application;

import application.log.Logs;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import org.slf4j.Logger;

/** Décrit la machine au lancement, pour qu'un log d'erreur dise sur quoi le jeu tournait. */
final class SystemInfo {

    private static final Logger LOG = Logs.get("app");

    private SystemInfo() {}

    static void log() {
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        Runtime rt = Runtime.getRuntime();
        LOG.info(
                "Bubble Society : {} {} ({}), {} processeurs, Java {} ({})",
                os.getName(),
                os.getVersion(),
                os.getArch(),
                os.getAvailableProcessors(),
                System.getProperty("java.version"),
                System.getProperty("java.vendor"));
        LOG.debug(
                "Mémoire max {} Mo, répertoire {}",
                rt.maxMemory() / (1024 * 1024),
                System.getProperty("user.dir"));
        LOG.debug("Niveau des logs : {}", Logs.rootLevel());
    }
}
