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
package application.commands.command_list;

import application.Launcher;
import application.commands.Command;

public class CommandKill extends Command {

    private final Launcher launcher;

    public CommandKill(Launcher launcher) {
        super("quit", "quit", "quitte le jeu (ferme aussi la partie en cours)");
        this.launcher = launcher;
    }

    @Override
    public void execute(String[] args) {
        launcher.requestQuit();
    }
}
