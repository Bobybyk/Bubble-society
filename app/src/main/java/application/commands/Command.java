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
package application.commands;

/** Une commande de la console de debug. */
public abstract class Command {

    private final String name;
    private final String usage;
    private final String description;

    /**
     * @param name mot tapé pour la lancer
     * @param usage forme complète, avec ses arguments
     * @param description ce qu'elle fait, en une ligne
     */
    protected Command(String name, String usage, String description) {
        this.name = name;
        this.usage = usage;
        this.description = description;
    }

    public String name() {
        return name;
    }

    public String usage() {
        return usage;
    }

    public String description() {
        return description;
    }

    /**
     * @param args mots tapés, le nom de la commande compris (args[0])
     */
    public abstract void execute(String[] args);

    /** Message affiché quand les arguments sont faux. */
    protected void syntaxError() {
        System.out.println("Syntaxe : " + usage);
    }
}
