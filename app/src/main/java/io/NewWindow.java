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
import application.system.NewEngine;
import assets.Assets;
import audio.MusicEngine;
import audio.MusicEvents;
import audio.MusicPlayer;
import gui.Gui;
import imgui.app.Configuration;
import java.nio.DoubleBuffer;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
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

    private static final org.slf4j.Logger LOG = application.log.Logs.get("render");

    private Configuration config;

    private World world;
    private Camera camera;
    private TileRenderer tiles;
    private Shader shader;
    private Simulation simulation;
    private NewEngine engine;
    /** musique générative, ou null si elle est coupée */
    private MusicPlayer music;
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

        input = new Input(this.getHandle());

        vid = glfwGetVideoMode(glfwGetPrimaryMonitor());

        gui = new Gui(this, world, simulation, camera);

        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        GLFW.glfwSwapInterval(1 / 60);

        engine = new NewEngine(world, camera, vid, this, simulation);

        // musique générative, coupée avec -Dsociety.music=false
        if (!"false".equals(System.getProperty("society.music"))) {
            MusicEvents events = new MusicEvents();
            simulation.addListener(events);
            engine.setMusic(events);
            MusicEngine musicEngine = new MusicEngine(events);
            musicEngine.setVolume(Float.parseFloat(System.getProperty("society.volume", "0.8")));
            music = new MusicPlayer(musicEngine);
        }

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
                        LOG.debug("Zoom : échelle {}", world.getScale());
                    }
                });

        GLFW.glfwSetWindowSizeCallback(
                handle,
                new GLFWWindowSizeCallback() {
                    @Override
                    public void invoke(final long window, final int width, final int height) {
                        LOG.debug("Fenêtre redimensionnée : {} x {}", width, height);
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
        DoubleBuffer posX = BufferUtils.createDoubleBuffer(1);
        DoubleBuffer posY = BufferUtils.createDoubleBuffer(1);

        GLFW.glfwGetCursorPos(this.getHandle(), posX, posY);

        return new int[] {(int) posX.get(0), (int) posY.get(0)};
    }

    public void launch() {

        engine.start();
        if (music != null) {
            music.start();
        }

        this.run();
        if (music != null) {
            music.shutdown();
        }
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
        gui.render();
    }
}
