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
import simulation.economy.Economy;
import simulation.zone.Zone;

/** Affiche les points de construction et les zones. */
public class CommandPoints extends Command {

    public CommandPoints() {
        super("150");
    }

    @Override
    public void execute(String[] args) {
        if (DebugType.gc == null) {
            System.out.println("grapique engine doesn't run");
            return;
        }
        synchronized (DebugType.gc.getSimulation()) {
            Economy economy = DebugType.gc.getSimulation().getEconomy();
            System.out.printf(
                    "points: %.1f (last second: +%.2f / -%.2f)%n",
                    economy.points(), economy.lastIncome(), economy.lastExpense());
            for (Zone z : DebugType.gc.getSimulation().getZoneManager().zones()) {
                System.out.printf(
                        "zone %d: %s, center (%.0f, %.0f), %d/%d balls, %d hp%n",
                        z.id(),
                        z.getType(),
                        z.centerX(),
                        z.centerY(),
                        z.occupants().size(),
                        z.capacity(),
                        z.hp());
            }
        }
    }
}
