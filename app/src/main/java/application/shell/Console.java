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
package application.shell;

import application.Launcher;
import application.commands.Command;
import application.commands.command_list.CommandHelp;
import application.commands.command_list.CommandKill;
import application.commands.command_list.CommandLog;
import application.commands.command_list.CommandPoints;
import application.commands.command_list.CommandRun;
import application.commands.command_list.CommandSetWander;
import application.commands.command_list.CommandZone;
import application.log.Logs;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;

/**
 * Console de debug : lit des commandes dans le terminal pendant que le jeu tourne. Elle n'existe
 * qu'avec l'option --console (ou --no-window) ; le jeu se lance très bien sans elle.
 */
public class Console extends Thread {

    private static final Logger LOG = Logs.get("app");

    private final Map<String, Command> commands = new LinkedHashMap<>();
    /** anciens noms, gardés pour l'habitude */
    private final Map<String, String> aliases = Map.of("kill", "quit", "exit", "quit");
    private final Launcher launcher;

    public Console(Launcher launcher) {
        this.launcher = launcher;
        setName("console");
        // ne retient pas le programme quand la partie est finie
        setDaemon(true);
        add(new CommandHelp(this));
        add(new CommandRun(launcher));
        add(new CommandKill(launcher));
        add(new CommandLog());
        add(new CommandSetWander());
        add(new CommandPoints());
        add(new CommandZone());
    }

    private void add(Command c) {
        commands.put(c.name(), c);
    }

    public Collection<Command> commands() {
        return Collections.unmodifiableCollection(commands.values());
    }

    @Override
    public void run() {
        LOG.info("Console de debug prête : help pour la liste des commandes");
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        try {
            String line;
            prompt();
            while ((line = in.readLine()) != null) {
                process(line.trim());
                prompt();
            }
            LOG.debug("Entrée standard fermée, la console s'arrête");
        } catch (IOException e) {
            LOG.warn("La console ne peut plus lire le terminal", e);
        }
        launcher.consoleClosed();
    }

    private static void prompt() {
        System.out.print("society> ");
        System.out.flush();
    }

    private void process(String line) {
        if (line.isEmpty()) {
            return;
        }
        String[] args = line.split("\\s+");
        Command c = commands.get(aliases.getOrDefault(args[0], args[0]));
        if (c == null) {
            System.out.println("Commande inconnue : " + args[0] + " (help pour la liste)");
            return;
        }
        LOG.debug("Commande : {}", line);
        try {
            c.execute(args);
        } catch (RuntimeException e) {
            LOG.error("La commande {} a échoué", args[0], e);
        }
    }
}
