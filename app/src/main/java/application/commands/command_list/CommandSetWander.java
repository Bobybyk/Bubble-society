package application.commands.command_list;

import application.commands.Command;
import application.system.NewEngine;
import simulation.Simulation;

public class CommandSetWander extends Command {

    public CommandSetWander() {
        super("wander", "wander <0|1>", "arrête (0) ou relance (1) les déplacements des boules");
    }

    @Override
    public void execute(String[] args) {
        if (args.length == 2) {
            int value;
            try {
                value = Integer.parseInt(args[1]);
                Simulation sim = NewEngine.currentSimulation();
                if (sim == null) {
                    System.out.println("Aucune partie en cours.");
                    return;
                }
                if (value == 0) {
                    sim.setWandering(false);
                    return;
                }
                if (value == 1) {
                    sim.setWandering(true);
                    return;
                }
            } catch (NumberFormatException e) {
            }
        }
        syntaxError();
    }
}
