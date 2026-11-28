package io;

import static org.lwjgl.glfw.GLFW.glfwGetPrimaryMonitor;
import static org.lwjgl.glfw.GLFW.glfwGetVideoMode;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSwapBuffers;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.opengl.GL11.GL_BLEND;
import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.glBlendFunc;
import static org.lwjgl.opengl.GL11.glEnable;
import static org.lwjgl.opengl.GL11.glViewport;

import application.debug.DebugLogger;
import application.debug.DebugType;
import application.debug.FrameStats;
import application.system.NewEngine;
import assets.Assets;
import gui.Gui;
import imgui.app.Configuration;
import java.nio.DoubleBuffer;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWScrollCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.glfw.GLFWWindowSizeCallback;
import render.Camera;
import render.Shader;
import render.TextureManager;
import simulation.Faction;
import simulation.Simulation;
import world.TileRenderer;
import world.World;

/** The window displayed by the OS to render the game in */
public class NewWindow extends imgui.app.Window {

    private Configuration config;

    private World world;
    private Camera camera;
    private TileRenderer tiles;
    private Shader shader;
    private Simulation simulation;
    private NewEngine engine;
    private GLFWVidMode vid;
    private Gui gui;

    private Input input;

    public NewWindow(String title) {

        config = new Configuration();
        config.setTitle(title);
        this.init(config);
        this.setCallBacks();

        camera = new Camera(this.getWidth(), this.getHeight());

        tiles = new TileRenderer();
        Assets.initAsset();

        TextureManager.init();

        shader = new Shader("shader");

        simulation = new Simulation();
        world = new World("vanilla", camera, simulation);
        // mesure de performance : population de départ imposée (-Dsociety.perf.spawn=150)
        for (int i = Integer.getInteger("society.perf.spawn", 0); i > 0; i--) {
            simulation.spawnRandom(i % 4 == 0 ? Faction.RED : Faction.BLUE);
        }

        input = new Input(this.getHandle());

        vid = glfwGetVideoMode(glfwGetPrimaryMonitor());

        gui = new Gui(this, world, simulation, camera);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        // synchronisation verticale : une image par rafraîchissement de l'écran (1 / 60 valait 0 en
        // division entière, ce qui la coupait et laissait le rendu tourner sans limite)
        GLFW.glfwSwapInterval(1);

        engine = new NewEngine(world, camera, vid, this, simulation);

        this.launch();
    }

    /**
     * Configures the action to perform when:
     *
     * <ul>
     *   <li>the mouse wheel is scrolled
     *   <li>the window is resized
     * </ul>
     */
    public void setCallBacks() {
        NewWindow nWin = this;
        GLFW.glfwSetScrollCallback(
                this.getHandle(),
                new GLFWScrollCallback() {
                    @Override
                    public void invoke(long win, double dx, double dy) {
                        world.setScale((int) dy, nWin, camera);
                        DebugLogger.print(DebugType.RESIZE, "world scale : " + world.getScale());
                    }
                });

        GLFW.glfwSetWindowSizeCallback(
                handle,
                new GLFWWindowSizeCallback() {
                    @Override
                    public void invoke(final long window, final int width, final int height) {
                        camera.setProjection(width, height);
                        glViewport(0, 0, width, height);
                        config.setWidth(width);
                        config.setHeight(height);
                        world.calculateView(nWin);
                    }
                });

        GLFW.glfwSetKeyCallback(
                handle,
                new GLFWKeyCallback() {
                    @Override
                    public void invoke(long window, int key, int scancode, int action, int mods) {
                        // Do nothing but defining to avoid exceptions
                    }
                });
    }

    public int getWidth() {
        return config.getWidth();
    }

    public int getHeight() {
        return config.getHeight();
    }

    public Input getInput() {
        return input;
    }

    public boolean shouldClose() {
        return glfwWindowShouldClose(this.getHandle());
    }

    public void swapBuffers() {
        glfwSwapBuffers(this.getHandle());
    }

    public void update() {
        input.update();
        glfwPollEvents();
    }

    public int[] getMousePosition() {
        // tampons pris sur la pile native du thread appelant (moteur ou rendu), sans allocation
        try (MemoryStack stack = MemoryStack.stackPush()) {
            DoubleBuffer posX = stack.mallocDouble(1);
            DoubleBuffer posY = stack.mallocDouble(1);
            GLFW.glfwGetCursorPos(this.getHandle(), posX, posY);
            return new int[] {(int) posX.get(0), (int) posY.get(0)};
        }
    }

    public void launch() {

        engine.start();

        this.run();
        this.dispose();
        Assets.deleteAsset();
    }

    public void checkInputs() {
        // déplacement de la caméra
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_A)) {
            camera.getPosition().sub(new Vector3f(-5, 0, 0));
        }
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_D)) {
            camera.getPosition().sub(new Vector3f(5, 0, 0));
        }
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_W)) {
            camera.getPosition().sub(new Vector3f(0, 5, 0));
        }
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_S)) {
            camera.getPosition().sub(new Vector3f(0, -5, 0));
        }
        // outils de construction
        Gui.Tool[] tools = Gui.Tool.values();
        for (int i = 0; i < tools.length; i++) {
            if (this.getInput().isKeyPressed(GLFW.GLFW_KEY_1 + i)) {
                gui.setTool(tools[i]);
            }
        }
        // spawn followers
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_F)) {
            synchronized (simulation) {
                simulation.spawnRandom(Faction.BLUE);
            }
        }
        // spawn insurgents
        if (this.getInput().isKeyDown(GLFW.GLFW_KEY_I)) {
            synchronized (simulation) {
                simulation.spawnRandom(Faction.RED);
            }
        }
    }

    @Override
    public void process() {

        /*
         * All renders must be done here
         * ==============================
         */

        FrameStats.frame();
        world.calculateView(this);
        world.render(tiles, shader, camera);

        /*
         * Detect inputs (before update(), which stores the key states for isKeyPressed)
         * =====================
         */
        this.checkInputs();
        this.update();

        /*
         * Player interface (ImGui): tools, build points, context menu
         * ====================
         */
        long guiStart = FrameStats.now();
        gui.render();
        FrameStats.add(FrameStats.GUI, guiStart);
    }
}
