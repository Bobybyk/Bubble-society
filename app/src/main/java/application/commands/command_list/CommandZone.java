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
import application.system.NewEngine;
import simulation.Simulation;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;
import simulation.zone.ZoneType;

/** zone <id> <gen|regen|yellow> : change le type d'une zone. */
public class CommandZone extends Command {

    public CommandZone() {
        super("zone", "zone <id> <gen|regen|yellow>", "change le type d'une zone");
    }

    @Override
    public void execute(String[] args) {
        Simulation sim = NewEngine.currentSimulation();
        if (sim == null) {
            System.out.println("Aucune partie en cours.");
            return;
        }
        synchronized (sim) {
            if (args.length != 3) {
                syntaxError();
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
                    syntaxError();
                    return;
            }
            ZoneManager zones = sim.getZoneManager();
            for (Zone z : zones.zones()) {
                if (String.valueOf(z.id()).equals(args[1])) {
                    if (!zones.assignType(z, type)) {
                        System.out.println("La zone " + z.id() + " est tenue par les rouges.");
                    }
                    return;
                }
            }
            System.out.println("Pas de zone " + args[1] + ".");
        }
    }
}
