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
import application.debug.DebugType;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;
import simulation.zone.ZoneType;

/** zone <id> <gen|regen|yellow> : change le type d'une zone. */
public class CommandZone extends Command {

    public CommandZone() {
        super("160");
    }

    @Override
    public void execute(String[] args) {
        if (DebugType.gc == null) {
            System.out.println("grapique engine doesn't run");
            return;
        }
        synchronized (DebugType.gc.getSimulation()) {
            if (args.length != 3) {
                System.out.println("Command syntax error");
                return;
            }
            ZoneType type;
            switch (args[2].toLowerCase()) {
                case "gen":
                    type = ZoneType.GENERATION;
                    break;
                case "regen":
                    type = ZoneType.REGENERATION;
                    break;
                case "yellow":
                    type = ZoneType.YELLOW;
                    break;
                default:
                    System.out.println("Command syntax error");
                    return;
            }
            ZoneManager zones = DebugType.gc.getSimulation().getZoneManager();
            for (Zone z : zones.zones()) {
                if (String.valueOf(z.id()).equals(args[1])) {
                    if (!zones.assignType(z, type)) {
                        System.out.println("zone " + z.id() + " is held by red balls");
                    }
                    return;
                }
            }
            System.out.println("no zone " + args[1]);
        }
    }
}
