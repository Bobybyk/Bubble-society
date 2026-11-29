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
import application.log.Logs;
import java.util.Map;

/** Affiche ou change le niveau des logs pendant la partie. */
public class CommandLog extends Command {

    public CommandLog() {
        super(
                "log",
                "log [<canal|all> <niveau>]",
                "niveaux des logs (error, warn, info, debug, trace, off) ; sans argument : état");
    }

    @Override
    public void execute(String[] args) {
        if (args.length == 1 || (args.length == 2 && args[1].equalsIgnoreCase("list"))) {
            list();
            return;
        }
        if (args.length != 3) {
            syntaxError();
            return;
        }
        try {
            Logs.setLevel(args[1], Logs.parseLevel(args[2]));
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
            return;
        }
        System.out.println(args[1].toLowerCase() + " : " + args[2].toUpperCase());
    }

    private void list() {
        System.out.println("Niveau commun : " + Logs.rootLevel());
        for (Map.Entry<String, String> e : Logs.channels().entrySet()) {
            String name = e.getKey();
            String level = Logs.effectiveLevel(name).toString();
            System.out.printf(
                    "  %-10s %-5s%s  %s%n",
                    name, level, Logs.hasOwnLevel(name) ? "*" : " ", e.getValue());
        }
        System.out.println("(* : réglé pour ce canal seulement)");
    }
}
