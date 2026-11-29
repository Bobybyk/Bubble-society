package application.commands.command_list;

import application.commands.Command;
import application.debug.DebugType;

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
                if (DebugType.gc == null) {
                    System.out.println("Aucune partie en cours.");
                    return;
                }
                if (value == 0) {

                    DebugType.gc.getSimulation().setWandering(false);
                    return;
                }
                if (value == 1) {
                    DebugType.gc.getSimulation().setWandering(true);
                    return;
                }
            } catch (NumberFormatException e) {
            }
        }
        syntaxError();
    }
}
