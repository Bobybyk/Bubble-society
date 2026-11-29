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

import application.debug.FrameStats;
import application.log.Logs;
import application.system.NewEngine;
import assets.Assets;
import audio.MusicEngine;
import audio.MusicEvents;
import audio.MusicPlayer;
import gui.Gui;
import imgui.app.Configuration;
import java.nio.DoubleBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWScrollCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.glfw.GLFWWindowSizeCallback;
import org.slf4j.Logger;
import render.Camera;
import render.Shader;
import render.TextureManager;
import simulation.Faction;
import simulation.Simulation;
import world.TileRenderer;
import world.World;

/** The window displayed by the OS to render the game in */
public class NewWindow extends imgui.app.Window {

    private static final Logger LOG = Logs.get("render");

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

    /** vitesse de défilement de la carte, en pixels par seconde (5 pixels par pas à 60 pas/s) */
    private static final float CAMERA_SPEED = 300f;
    /** moment de la dernière image, pour un défilement à vitesse constante */
    private double lastCameraMove = -1;

    /**
     * Fait défiler la carte (bord de l'écran ou touches ZQSD/WASD) d'une distance proportionnelle au
     * temps écoulé depuis l'image précédente. Le défilement se fait ici, sur le thread de rendu, juste
     * avant de dessiner : chaque image avance donc exactement de ce qu'il faut, quel que soit le
     * rafraîchissement de l'écran. Avant, la caméra avançait par pas de 5 pixels au rythme de la
     * simulation (60 par seconde) : sur un écran à une autre fréquence, certaines images ne bougeaient
     * pas et d'autres sautaient de 10 pixels, d'où de petits à-coups.
     */
    private void moveCamera() {
        double now = io.Timer.getTime();
        double dt = lastCameraMove < 0 ? 0 : Math.min(0.1, now - lastCameraMove);
        lastCameraMove = now;
        float step = (float) (CAMERA_SPEED * dt);

        int[] mouse = getMousePosition();
        int w = getWidth();
        int h = getHeight();
        float dx = 0;
        float dy = 0;
        if (mouse[0] <= 15 || input.isKeyDown(GLFW.GLFW_KEY_A)) {
            dx += step;
        }
        if (mouse[0] >= w - 15 && mouse[0] <= w + 15 || input.isKeyDown(GLFW.GLFW_KEY_D)) {
            dx -= step;
        }
        if (mouse[1] <= 15 || input.isKeyDown(GLFW.GLFW_KEY_W)) {
            dy -= step;
        }
        if (mouse[1] >= h - 15 && mouse[1] <= h + 15 || input.isKeyDown(GLFW.GLFW_KEY_S)) {
            dy += step;
        }
        // bord de l'écran et touche ensemble n'accélèrent pas
        dx = Math.max(-step, Math.min(step, dx));
        dy = Math.max(-step, Math.min(step, dy));
        camera.getPosition().add(dx, dy, 0);
        world.correctCamera(camera, this);
    }

    public void checkInputs() {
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
        moveCamera();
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
