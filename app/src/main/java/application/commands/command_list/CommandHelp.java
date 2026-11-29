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

import application.commands.Command;
import application.shell.Console;

public class CommandHelp extends Command {

    private final Console console;

    public CommandHelp(Console console) {
        super("help", "help", "liste les commandes");
        this.console = console;
    }

    @Override
    public void execute(String[] args) {
        int width = 0;
        for (Command c : console.commands()) {
            width = Math.max(width, c.usage().length());
        }
        System.out.println("Commandes :");
        for (Command c : console.commands()) {
            System.out.printf("  %-" + width + "s  %s%n", c.usage(), c.description());
        }
    }
}
