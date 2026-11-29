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
package gui;

import imgui.ImColor;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiMouseButton;
import imgui.flag.ImGuiWindowFlags;
import io.NewWindow;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import render.Camera;
import simulation.Faction;
import simulation.Simulation;
import simulation.economy.Economy;
import simulation.zone.Cell;
import simulation.zone.WallGrid;
import simulation.zone.Zone;
import simulation.zone.ZoneManager;
import simulation.zone.ZoneType;
import world.World;

/**
 * Interface du joueur, en ImGui : panneau d'outils de construction, points de construction, menu
 * contextuel (clic droit) sur la carte et surimpression des zones.
 *
 * <p>Toutes les lectures et écritures de la simulation se font sous son verrou, car elle avance sur
 * le thread du moteur.
 */
public class Gui {

    private static final Logger LOG = LoggerFactory.getLogger("society.ui");

    /** Outils de construction, choisis dans le panneau ou au clavier (1 à 4). */
    public enum Tool {
        INSPECT("Inspecter", "Clic gauche : infos sur la tuile"),
        WALL("Mur", "Clic gauche (maintenu) : poser des murs"),
        ZONE("Zone", "Glisser : tracer le contour d'une zone"),
        ERASE("Démolir", "Clic gauche (maintenu) : retirer des murs"),
        YELLOW("Jaune", "Clic gauche dans une zone : y rattacher une boule jaune");

        public final String label;
        public final String hint;

        Tool(String label, String hint) {
            this.label = label;
            this.hint = hint;
        }
    }

    private static final String CONTEXT_POPUP = "context_menu";
    private static final ZoneType[] PLAYER_TYPES = {
        ZoneType.GENERATION, ZoneType.REGENERATION, ZoneType.YELLOW
    };

    private final NewWindow window;
    private final World world;
    private final Simulation simulation;
    private final Camera camera;

    private Tool tool = Tool.INSPECT;
    private ZoneType newZoneType = ZoneType.GENERATION;
    private boolean overlay = true;

    /** début du tracé d'une zone, ou null */
    private int[] dragStart;
    /** tuile visée par le menu contextuel */
    private int[] contextTile;
    /** tuile inspectée avec l'outil Inspecter */
    private int[] inspected;
    private String lastMessage = "";

    /** Affiche un message au joueur, et le note dans les logs quand il change. */
    private void say(String message) {
        if (!message.equals(lastMessage)) {
            LOG.debug("Message au joueur : {}", message);
        }
        lastMessage = message;
    }

    public Gui(NewWindow window, World world, Simulation simulation, Camera camera) {
        this.window = window;
        this.world = world;
        this.simulation = simulation;
        this.camera = camera;
    }

    public Tool getTool() {
        return tool;
    }

    public void setTool(Tool tool) {
        if (tool != this.tool) {
            LOG.debug("Outil : {}", tool);
        }
        this.tool = tool;
        this.dragStart = null;
    }

    /** À appeler à chaque image, entre le rendu du monde et la fin de la frame ImGui. */
    public void render() {
        synchronized (simulation) {
            if (overlay) {
                drawZones();
            }
            drawToolPreview();
            drawPanel();
            handleMouse();
            drawContextMenu();
        }
    }

    // ------------------------------------------------------------------ panneau

    private void drawPanel() {
        ImGui.setNextWindowPos(10, 10, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSize(260, 0, ImGuiCond.FirstUseEver);
        if (ImGui.begin("Société", ImGuiWindowFlags.AlwaysAutoResize)) {
            Economy eco = simulation.getEconomy();
            ImGui.text(String.format("Points : %.0f", eco.points()));
            ImGui.textColored(
                    0.5f,
                    1f,
                    0.5f,
                    1f,
                    String.format("+%.2f/s", eco.lastIncome() / Economy.PERIOD_SECONDS));
            ImGui.sameLine();
            ImGui.textColored(
                    1f,
                    0.5f,
                    0.5f,
                    1f,
                    String.format("-%.2f/s", eco.lastExpense() / Economy.PERIOD_SECONDS));
            ImGui.text(
                    "Boules : "
                            + simulation.countAlive(Faction.BLUE)
                            + " bleues, "
                            + simulation.countAlive(Faction.GREEN)
                            + " vertes, "
                            + simulation.countAlive(Faction.RED)
                            + " rouges, "
                            + simulation.countAlive(Faction.YELLOW)
                            + " jaunes");
            if (simulation.getOutcome() != null) {
                ImGui.textColored(1f, 0.3f, 0.3f, 1f, "Partie perdue : plus aucune boule bleue.");
            }
            ImGui.text("Zones : " + simulation.getZoneManager().zones().size());

            ImGui.separator();
            ImGui.text("Outils");
            Tool[] tools = Tool.values();
            for (int i = 0; i < tools.length; i++) {
                if (ImGui.radioButton((i + 1) + ". " + tools[i].label, tool == tools[i])) {
                    setTool(tools[i]);
                }
            }
            ImGui.textDisabled(tool.hint);
            if (tool == Tool.WALL) {
                ImGui.textDisabled(String.format("%.0f points le mur", Economy.WALL_COST));
            }
            if (tool == Tool.ERASE) {
                ImGui.textDisabled(String.format("rend %.0f points par mur", Economy.WALL_REFUND));
            }
            if (tool == Tool.ZONE) {
                ImGui.text("Type de la nouvelle zone");
                for (ZoneType t : PLAYER_TYPES) {
                    if (ImGui.radioButton(typeLabel(t), newZoneType == t)) {
                        newZoneType = t;
                    }
                }
            }

            ImGui.separator();
            if (ImGui.checkbox("Afficher les zones", overlay)) {
                overlay = !overlay;
            }
            if (inspected != null) {
                ImGui.separator();
                describeTile(inspected[0], inspected[1]);
            }
            if (!lastMessage.isEmpty()) {
                ImGui.separator();
                ImGui.textWrapped(lastMessage);
            }
            ImGui.textDisabled("Clic droit sur la carte : menu");
        }
        ImGui.end();
    }

    // ------------------------------------------------------------------ souris

    private void handleMouse() {
        if (ImGui.getIO().getWantCaptureMouse()) {
            // la souris est sur une fenêtre ImGui : ne pas construire au travers
            return;
        }
        int[] tile = mouseTile();
        boolean inside = world.isInside(tile[0], tile[1]);

        if (ImGui.isMouseClicked(ImGuiMouseButton.Right)) {
            contextTile = tile;
            dragStart = null;
            ImGui.openPopup(CONTEXT_POPUP);
            return;
        }

        switch (tool) {
            case INSPECT:
                if (ImGui.isMouseClicked(ImGuiMouseButton.Left)) {
                    inspected = tile;
                }
                break;
            case WALL:
                if (ImGui.isMouseDown(ImGuiMouseButton.Left) && inside) {
                    buyWall(tile[0], tile[1], false);
                }
                break;
            case ERASE:
                if (ImGui.isMouseDown(ImGuiMouseButton.Left) && inside) {
                    simulation.getEconomy().sellWall(tile[0], tile[1]);
                }
                break;
            case YELLOW:
                if (ImGui.isMouseClicked(ImGuiMouseButton.Left) && inside) {
                    placeYellow(tile[0], tile[1]);
                }
                break;
            case ZONE:
                if (ImGui.isMouseClicked(ImGuiMouseButton.Left) && inside) {
                    dragStart = tile;
                }
                if (dragStart != null && ImGui.isMouseReleased(ImGuiMouseButton.Left)) {
                    int[] end = clampToMap(tile);
                    buildZone(dragStart[0], dragStart[1], end[0], end[1]);
                    dragStart = null;
                }
                break;
            default:
                break;
        }
    }

    private int[] mouseTile() {
        return world.tileAtScreen(ImGui.getMousePosX(), ImGui.getMousePosY(), camera, window);
    }

    private int[] clampToMap(int[] tile) {
        int x = Math.max(0, Math.min(world.getMapWidth() - 1, tile[0]));
        int y = Math.max(0, Math.min(world.getMapHeight() - 1, tile[1]));
        return new int[] {x, y};
    }

    private void buyWall(int x, int y, boolean report) {
        Economy eco = simulation.getEconomy();
        if (simulation.getWalls().isWall(x, y)) {
            return;
        }
        if (eco.buyWall(x, y)) {
            if (report) {
                say("Mur construit en (" + x + ", " + y + ").");
            }
        } else if (!eco.canAfford(Economy.WALL_COST)) {
            say("Pas assez de points pour un mur.");
        }
    }

    /** HYPOTHÈSE : PV d'une boule jaune posée par le joueur. */
    private static final int YELLOW_HP = 60;

    private void placeYellow(int x, int y) {
        Zone z = simulation.getZoneManager().zoneAt(x, y);
        if (z == null) {
            say("Cliquez à l'intérieur d'une zone pour y rattacher une jaune.");
        } else if (simulation.getEconomy().spend(Economy.YELLOW_COST)) {
            simulation.spawnYellow(z, YELLOW_HP, x, y); // sort par le mur le plus proche du clic
            say(String.format("Boule jaune posée (%.0f points).", Economy.YELLOW_COST));
        } else {
            say(String.format("Pas assez de points (il en faut %.0f).", Economy.YELLOW_COST));
        }
    }

    private void buildZone(int x0, int y0, int x1, int y1) {
        Economy eco = simulation.getEconomy();
        double cost = eco.rectangleCost(x0, y0, x1, y1);
        Zone z = eco.buildRectangleZone(x0, y0, x1, y1, newZoneType);
        if (z != null) {
            say(
                    String.format(
                            "Zone %s créée : %d places, %.0f points.",
                            typeLabel(z.getType()).toLowerCase(), z.capacity(), cost));
        } else if (Math.abs(x1 - x0) < 2 || Math.abs(y1 - y0) < 2) {
            say("Zone trop petite : il faut au moins 3 x 3 tuiles de contour.");
        } else if (!eco.canAfford(cost)) {
            say(String.format("Pas assez de points (il en faut %.0f).", cost));
        } else {
            say("Le contour ne ferme pas de zone.");
        }
    }

    // ------------------------------------------------------------------ menu contextuel

    private void drawContextMenu() {
        if (!ImGui.beginPopup(CONTEXT_POPUP)) {
            return;
        }
        int x = contextTile[0];
        int y = contextTile[1];
        ImGui.textDisabled("Tuile (" + x + ", " + y + ")");
        ImGui.separator();

        ZoneManager zones = simulation.getZoneManager();
        WallGrid walls = simulation.getWalls();
        Economy eco = simulation.getEconomy();
        Zone zone = zones.zoneAt(x, y);
        boolean inside = world.isInside(x, y);

        if (zone != null) {
            ImGui.text(
                    "Zone "
                            + typeLabel(zone.getType()).toLowerCase()
                            + " : "
                            + zone.occupants().size()
                            + "/"
                            + zone.capacity()
                            + " boules");
            boolean red = zone.getType() == ZoneType.RED_GENERATION;
            if (ImGui.beginMenu("Changer le type", !red)) {
                for (ZoneType t : PLAYER_TYPES) {
                    if (ImGui.menuItem(typeLabel(t), "", zone.getType() == t)) {
                        zones.assignType(zone, t);
                    }
                }
                ImGui.endMenu();
            }
            if (red) {
                ImGui.textDisabled("Tenue par les rouges");
            }
            if (ImGui.menuItem(
                    String.format(
                            "Démolir la zone (+%.0f)", zone.borderCells().size() * Economy.WALL_REFUND))) {
                for (long c : List.copyOf(zone.borderCells())) {
                    eco.sellWall(Cell.x(c), Cell.y(c));
                }
                say("Zone démolie.");
            }
        } else if (walls.isWall(x, y)) {
            ImGui.text(
                    "Mur : " + walls.hp(x, y) + "/" + WallGrid.WALL_MAX_HP + " PV");
            if (ImGui.menuItem(String.format("Retirer le mur (+%.0f)", Economy.WALL_REFUND))) {
                eco.sellWall(x, y);
            }
        } else if (inside) {
            if (ImGui.menuItem(
                    String.format("Construire un mur (-%.0f)", Economy.WALL_COST),
                    "",
                    false,
                    eco.canAfford(Economy.WALL_COST))) {
                buyWall(x, y, true);
            }
            if (ImGui.menuItem("Tracer une zone à partir d'ici")) {
                setTool(Tool.ZONE);
                say("Glisse jusqu'au coin opposé de la zone.");
            }
        } else {
            ImGui.textDisabled("Hors de la carte");
        }

        ImGui.separator();
        if (ImGui.beginMenu("Outil")) {
            for (Tool t : Tool.values()) {
                if (ImGui.menuItem(t.label, "", tool == t)) {
                    setTool(t);
                }
            }
            ImGui.endMenu();
        }
        ImGui.endPopup();
    }

    private void describeTile(int x, int y) {
        Zone zone = simulation.getZoneManager().zoneAt(x, y);
        ImGui.text("Tuile (" + x + ", " + y + ")");
        if (zone != null) {
            ImGui.text("Zone " + typeLabel(zone.getType()).toLowerCase());
            ImGui.text(
                    zone.size()
                            + " tuiles, "
                            + zone.occupants().size()
                            + "/"
                            + zone.capacity()
                            + " boules");
            ImGui.text("Murs : " + zone.hp() + " PV");
        } else if (simulation.getWalls().isWall(x, y)) {
            ImGui.text("Mur : " + simulation.getWalls().hp(x, y) + " PV");
        } else {
            ImGui.textDisabled("Rien ici");
        }
    }

    // ------------------------------------------------------------------ dessins

    private void drawZones() {
        ImDrawList draw = ImGui.getBackgroundDrawList();
        float size = world.tileScreenSize();
        for (Zone z : simulation.getZoneManager().zones()) {
            // le sol des zones est déjà dessiné dans leur couleur : ici, juste un léger rappel
            int color = typeColor(z.getType(), 0.07f);
            for (long c : z.interiorCells()) {
                float[] p = world.tileToScreen(Cell.x(c), Cell.y(c), camera, window);
                if (onScreen(p, size)) {
                    draw.addRectFilled(p[0], p[1], p[0] + size, p[1] + size, color);
                }
            }
            float[] center =
                    world.tileToScreen(
                            (int) Math.round(z.centerX()), (int) Math.round(z.centerY()), camera, window);
            if (onScreen(center, size)) {
                draw.addText(
                        center[0],
                        center[1],
                        ImColor.rgba(255, 255, 255, 230),
                        z.occupants().size() + "/" + z.capacity());
            }
        }
    }

    private void drawToolPreview() {
        if (ImGui.getIO().getWantCaptureMouse()) {
            return;
        }
        ImDrawList draw = ImGui.getForegroundDrawList();
        float size = world.tileScreenSize();
        int[] tile = mouseTile();

        if (tool == Tool.ZONE && dragStart != null) {
            int[] end = clampToMap(tile);
            Economy eco = simulation.getEconomy();
            double cost = eco.rectangleCost(dragStart[0], dragStart[1], end[0], end[1]);
            boolean ok =
                    eco.canAfford(cost)
                            && Math.abs(end[0] - dragStart[0]) >= 2
                            && Math.abs(end[1] - dragStart[1]) >= 2;
            int color = ok ? typeColor(newZoneType, 0.6f) : ImColor.rgba(230, 60, 60, 180);
            for (int[] c : Economy.rectangleOutline(dragStart[0], dragStart[1], end[0], end[1])) {
                float[] p = world.tileToScreen(c[0], c[1], camera, window);
                draw.addRectFilled(p[0], p[1], p[0] + size, p[1] + size, color);
            }
            float[] p = world.tileToScreen(end[0], end[1], camera, window);
            draw.addText(
                    p[0] + size,
                    p[1] + size,
                    ImColor.rgba(255, 255, 255, 255),
                    String.format("%.0f pts", cost));
            return;
        }
        if (tool != Tool.INSPECT && world.isInside(tile[0], tile[1])) {
            float[] p = world.tileToScreen(tile[0], tile[1], camera, window);
            int color =
                    tool == Tool.ERASE ? ImColor.rgba(230, 60, 60, 220) : ImColor.rgba(255, 255, 255, 200);
            draw.addRect(p[0], p[1], p[0] + size, p[1] + size, color, 0, 0, 2);
        }
    }

    private boolean onScreen(float[] p, float size) {
        return p[0] + size >= 0
                && p[1] + size >= 0
                && p[0] <= window.getWidth()
                && p[1] <= window.getHeight();
    }

    // ------------------------------------------------------------------ libellés

    public static String typeLabel(ZoneType t) {
        switch (t) {
            case GENERATION:
                return "Génération";
            case REGENERATION:
                return "Régénération";
            case YELLOW:
                return "Jaune";
            case RED_GENERATION:
                return "Rouge";
            default:
                return t.name();
        }
    }

    private static int typeColor(ZoneType t, float alpha) {
        int a = Math.round(alpha * 255);
        switch (t) {
            case GENERATION:
                return ImColor.rgba(60, 140, 255, a);
            case REGENERATION:
                return ImColor.rgba(70, 200, 90, a);
            case YELLOW:
                return ImColor.rgba(240, 210, 40, a);
            case RED_GENERATION:
            default:
                return ImColor.rgba(220, 50, 50, a);
        }
    }
}
