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

/** Lance une partie quand aucune n'est ouverte (console seule, ou après avoir fermé la fenêtre). */
public class CommandRun extends Command {

    private final Launcher launcher;

    public CommandRun(Launcher launcher) {
        super("run", "run", "lance une partie si aucune n'est ouverte");
        this.launcher = launcher;
    }

    @Override
    public void execute(String[] args) {
        if (!launcher.requestRun()) {
            System.out.println("Une partie est déjà ouverte.");
        }
    }
}
