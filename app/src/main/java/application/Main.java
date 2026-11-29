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
import org.slf4j.Logger;

/**
 * Point d'entrée du jeu : lit les options, règle les logs puis lance la partie.
 *
 * <p>{@code ./gradlew run} ouvre la fenêtre directement ; {@code ./gradlew run --args="--help"} liste les
 * options (console de debug, niveaux de logs, musique...).
 */
public final class Main {

    private Main() {}

    public static void main(String[] args) {
        LaunchOptions options;
        try {
            options = LaunchOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("society : " + e.getMessage());
            System.err.println("Options disponibles : --help");
            System.exit(2);
            return;
        }
        if (options.help()) {
            System.out.print(LaunchOptions.usage());
            return;
        }
        options.exportSystemProperties();
        try {
            configureLogs(options);
        } catch (IllegalArgumentException e) {
            System.err.println("society : " + e.getMessage());
            System.exit(2);
            return;
        }

        Logger log = Logs.get("app");
        Thread.setDefaultUncaughtExceptionHandler(
                (t, e) -> log.error("Erreur non rattrapée dans le thread {}", t.getName(), e));
        SystemInfo.log();

        System.exit(new Launcher(options).run());
    }

    /** Propriétés -D d'abord, puis options de la ligne de commande, qui ont le dernier mot. */
    private static void configureLogs(LaunchOptions options) {
        String fromProperty = System.getProperty("society.log");
        if (fromProperty != null) {
            Logs.apply(fromProperty);
        }
        if (options.logLevel() != null) {
            Logs.setLevel("all", Logs.parseLevel(options.logLevel()));
        }
        for (String spec : options.logChannels()) {
            Logs.apply(spec);
        }
        String file = options.logFile() != null ? options.logFile() : System.getProperty("society.log.file");
        if (file != null) {
            Logs.addFile(file);
        }
    }
}
