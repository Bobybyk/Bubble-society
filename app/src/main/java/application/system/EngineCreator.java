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
package application.system;

import application.debug.DebugType;

public class EngineCreator extends Thread {
    public static volatile VisualEngine gcEngine;

    public EngineCreator() {
        super("visual-engine");
    }

    @Override
    public void run() {
        try {
            gcEngine = new VisualEngine();
            DebugType.gc = gcEngine;
            gcEngine.run();
        } finally {
            // la fenêtre est fermée : le thread se termine de lui-même, sans Thread.stop()
            gcEngine = null;
            DebugType.gc = null;
        }
    }
}
