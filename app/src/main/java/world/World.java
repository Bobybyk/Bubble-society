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
package world;

import static org.lwjgl.opengl.GL11.GL_NEAREST;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL11.glBindTexture;
import static org.lwjgl.opengl.GL11.glGenTextures;
import static org.lwjgl.opengl.GL11.glPixelStorei;
import static org.lwjgl.opengl.GL11.glTexImage2D;
import static org.lwjgl.opengl.GL11.glTexParameteri;
import static org.lwjgl.opengl.GL11.glTexSubImage2D;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.glActiveTexture;

import application.debug.DebugLogger;
import application.debug.DebugType;
import application.debug.FrameStats;
import collision.AABB;
import entity.Entity;
import entity.FollowerDisplay;
import entity.InsurgentDisplay;
import entity.Transform;
import io.NewWindow;
import io.Timer;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import render.BallFx;
import render.Camera;
import render.Shader;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;
import simulation.SimulationListener;
import simulation.behavior.BallState;
import simulation.zone.WallGrid;
import simulation.zone.ZoneType;

/**
 * Vue du monde : carte de tuiles, caméra et entités affichées. L'état des boules vit dans {@link
 * Simulation} ; le monde se contente d'y associer une entité graphique par boule.
 *
 * <p>Le moteur fait avancer la simulation sur son propre thread en tenant le verrou de l'objet
 * {@link Simulation} ; le rendu prend ce même verrou pour lire l'état.
 */
public class World implements SimulationListener {

    private int viewX;
    private int viewY;
    private int width;
    private int height;
    private int scale;

    private byte[] tiles;

    private AABB[] boudingBoxes;

    private final Simulation simulation;

    /** une entité graphique par boule, vivante ou morte */
    private final HashMap<Ball, Entity> views = new LinkedHashMap<>();
    /** effets dessinés autour des boules, créé au premier rendu */
    private BallFx fx;
    /** sol et murs, créé au premier rendu */
    private Shader groundShader;
    /**
     * état des tuiles visibles, relevé sous le verrou et envoyé au shader du sol comme une texture
     * (4 octets par tuile, voir ground.fs) : tout le sol se dessine alors en un seul appel
     */
    private ByteBuffer cellData;
    private int cellTexture;
    private int cellTexWidth;
    private int cellTexHeight;
    /** murs qui tremblent cette image, redessinés seuls par-dessus : {tx, ty, k} à la suite */
    private int[] shaking = new int[48];
    private int shakingCount;
    /**
     * PV des murs vus à l'image précédente (0 = pas de mur), pour repérer les coups et les
     * effondrements, et moment du dernier coup reçu ; indexés par tuile de la carte
     */
    private int[] wallHp = new int[0];
    private double[] wallHit = new double[0];
    private final Matrix4f groundMatrix = new Matrix4f();
    private final Matrix4f effectMatrix = new Matrix4f();
    private final Vector4f areaUniform = new Vector4f();
    private final Vector4f soloUniform = new Vector4f();
    /** murs effondrés dont les éclats volent encore : {x, y, moment} */
    private final List<double[]> collapses = new ArrayList<>();
    /** durée d'un éclat orangé de coup, et de l'effondrement d'un mur */
    private static final double HIT_FLASH = 0.35;
    private static final double COLLAPSE_DURATION = 0.8;
    /** étincelles des coups en cours : {x, y, moment}, en coordonnées du monde */
    private final List<double[]> sparks = new ArrayList<>();
    private static final double SPARK_DURATION = 0.4;
    /** secousse d'un mur frappé, en unités du monde */
    private static final float WALL_SHAKE = 0.18f;

    private Matrix4f world;
    private Entity entity;

    private static int RESIZE_COEF = 32;

    public World(String world, Camera camera, Simulation simulation) {
        this.simulation = simulation;
        simulation.addListener(this);
        simulation.setObstacles(this::isSolidTile);
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            URL tilePath = loader.getResource("levels/" + world + "/tiles.png");
            URL entityPath = loader.getResource("levels/" + world + "/entities.png");
            BufferedImage tileSheet = ImageIO.read(tilePath);
            BufferedImage entitySheet = ImageIO.read(entityPath);

            this.width = tileSheet.getWidth();
            this.height = tileSheet.getHeight();
            this.scale = 16;

            this.world = new Matrix4f().setTranslation(new Vector3f(0));
            this.world.scale(scale);

            int[] colorTileSheet = tileSheet.getRGB(0, 0, width, height, null, 0, width);
            int[] colorEntitySheet = entitySheet.getRGB(0, 0, width, height, null, 0, width);

            this.tiles = new byte[width * height];
            this.boudingBoxes = new AABB[width * height];

            // bornes des murs de la carte, en coordonnées de tuiles

            // level loader
            for (int y = 0; y < height; y++) {

                for (int x = 0; x < width; x++) {

                    int red = (colorTileSheet[x + y * width] >> 16) & 0xFF;
                    int entityIndex = (colorEntitySheet[x + y * width] >> 16) & 0xFF;
                    int entityAlpha = (colorEntitySheet[x + y * width] >> 24) & 0xFF;

                    Tile t = red < Tile.tiles.length ? Tile.tiles[red] : null;
                    if (t != null) {
                        setTile(t, x, y);
                        if (t == Tile.zoneTile) {
                            // murs du niveau : offerts, gérés par la simulation
                            simulation.getWalls().place(x, y);
                        }
                    }
                    if (entityAlpha > 0) {
                        switch (entityIndex) {
                            case 1: /* follower */
                                simulation.spawnRandom(Faction.BLUE, x * 2, -y * 2);
                                camera.getPosition().set(new Vector3f(x * 2, -y * 2, 0).mul(-scale));
                                break;
                            case 2: /* insurgent */
                                simulation.spawnRandom(Faction.RED, x * 2, -y * 2);
                                break;
                            default: /* no entities */
                                break;
                        }
                    }
                }
            }
            simulation.getZoneManager().refresh();
            for (simulation.zone.Zone zone : simulation.getZoneManager().zones()) {
                DebugLogger.print(
                        DebugType.ZONE,
                        "new Zone Created : " + zone.size() + " tiles, capacity " + zone.capacity());
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------ simulation -> vue

    @Override
    public void onSpawned(Ball ball) {
        views.put(ball, createView(ball));
    }

    @Override
    public void onConverted(Ball ball, Faction from) {
        DebugLogger.print(DebugType.ENTITIES, "CONVERSION " + ball);
        Entity old = views.get(ball);
        Entity converted = createView(ball);
        converted.markConverted(ball.getFaction());
        if (old == entity) {
            entity = converted;
        }
        views.put(ball, converted);
    }

    @Override
    public void onDied(Ball ball) {
        DebugLogger.print(DebugType.ENTITIES, "DEATH " + ball);
    }

    private Entity createView(Ball ball) {
        Transform transform = new Transform();
        transform.pos.set((float) ball.getX(), (float) ball.getY(), 0);
        entity =
                ball.getFaction() == Faction.RED
                        ? new InsurgentDisplay(transform)
                        : new FollowerDisplay(transform);
        // HYPOTHÈSE : pas encore de textures vertes et jaunes, on teinte celle des bleues
        if (ball.getFaction() == Faction.GREEN) {
            entity.setTint(0.4f, 0.68f, 0.22f, 1f); // vert maladif
        } else if (ball.getFaction() == Faction.YELLOW) {
            entity.setTint(1f, 0.8f, 0.15f, 1f); // or
            transform.scale.mul(1.5f); // 1,5 fois plus grandes
        }
        return entity;
    }

    /**
     * Recopie l'état de la simulation dans les entités. À appeler en tenant le verrou de la
     * simulation.
     */
    private void syncEntities() {
        for (Map.Entry<Ball, Entity> e : views.entrySet()) {
            e.getValue().syncWith(e.getKey());
        }
        // une boule vient de prendre un coup : son agresseur s'élance, et des étincelles jaillissent
        for (Map.Entry<Ball, Entity> e : views.entrySet()) {
            if (!e.getValue().consumeHit()) {
                continue;
            }
            Ball victim = e.getKey();
            for (Ball b : simulation.getBalls()) {
                if (b.getMind().targetBall() == victim
                        && b.getMind().state() == BallState.ATTACK_BALL) {
                    Entity attacker = views.get(b);
                    if (attacker != null) {
                        attacker.lunge((float) victim.getX(), (float) victim.getY());
                    }
                    sparks.add(
                            new double[] {
                                (b.getX() + victim.getX()) / 2,
                                (b.getY() + victim.getY()) / 2,
                                Timer.getTime()
                            });
                    break;
                }
            }
        }
    }

    /**
     * Un mur vient de perdre des PV : la rouge qui l'assiège de plus près s'élance vers lui, et des
     * étincelles jaillissent sur la face frappée.
     */
    private void wallStruck(int tx, int ty, double now) {
        double wx = tx * 2.0;
        double wy = -ty * 2.0;
        Ball best = null;
        double bestD = 4.5;
        for (Ball b : simulation.getBalls()) {
            if (b.getFaction() != Faction.RED || b.getMind().state() != BallState.ATTACK_ZONE) {
                continue;
            }
            double d = Math.hypot(b.getX() - wx, b.getY() - wy);
            if (d < bestD) {
                bestD = d;
                best = b;
            }
        }
        double sx = wx;
        double sy = wy;
        if (best != null) {
            Entity e = views.get(best);
            if (e != null) {
                e.lunge((float) wx, (float) wy);
            }
            // point d'impact : sur le bord du mur, du côté de la rouge
            sx = wx + Math.max(-1, Math.min(1, best.getX() - wx));
            sy = wy + Math.max(-1, Math.min(1, best.getY() - wy));
        }
        sparks.add(new double[] {sx, sy, now});
    }

    public Simulation getSimulation() {
        return simulation;
    }

    // ------------------------------------------------------------------ tuiles

    private boolean isSolidTile(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= width || ty >= height) {
            return false;
        }
        Tile t = Tile.tiles[tiles[tx + ty * width]];
        // les murs de zone sont dans simulation.getWalls(), qui sait quand ils sont détruits
        return t != null && t.isSolid() && t != Tile.zoneTile;
    }

    public int getMapWidth() {
        return width;
    }

    public int getMapHeight() {
        return height;
    }

    /** @return true si la tuile est sur la carte chargée (seule zone où l'on peut construire). */
    public boolean isInside(int tx, int ty) {
        return tx >= 0 && ty >= 0 && tx < width && ty < height;
    }

    /**
     * Tuile sous un point de l'écran (pixels depuis le coin haut gauche de la fenêtre).
     *
     * <p>La tuile (tx, ty) est dessinée centrée en (tx * 2, -ty * 2) unités du monde, soit (tx * 2 *
     * scale, -ty * 2 * scale) pixels, décalés de la position de la caméra.
     */
    public int[] tileAtScreen(float mx, float my, Camera camera, NewWindow window) {
        float px = mx - window.getWidth() / 2f - camera.getPosition().x;
        float py = my - window.getHeight() / 2f + camera.getPosition().y;
        return new int[] {Math.round(px / (scale * 2f)), Math.round(py / (scale * 2f))};
    }

    /** Coin haut gauche d'une tuile à l'écran, en pixels. Inverse de {@link #tileAtScreen}. */
    public float[] tileToScreen(int tx, int ty, Camera camera, NewWindow window) {
        float cx = tx * scale * 2f + window.getWidth() / 2f + camera.getPosition().x;
        float cy = ty * scale * 2f + window.getHeight() / 2f - camera.getPosition().y;
        return new float[] {cx - scale, cy - scale};
    }

    /** Taille d'une tuile à l'écran, en pixels. */
    public float tileScreenSize() {
        return scale * 2f;
    }

    /** Étincelles des coups portés aux murs et aux boules. */
    private void renderSparks(Camera cam) {
        double now = Timer.getTime();
        Vector4f color = new Vector4f(1f, 0.65f, 0.2f, 1f);
        List<double[]> current;
        synchronized (simulation) {
            current = new ArrayList<>(sparks);
            sparks.removeIf(sp -> now - sp[2] >= SPARK_DURATION);
        }
        for (double[] sp : current) {
            float r = (float) ((now - sp[2]) / SPARK_DURATION);
            if (r >= 1) {
                continue;
            }
            Matrix4f m = cam.getProjection(effectMatrix).mul(world);
            m.translate((float) sp[0], (float) sp[1], 0).scale(2.4f);
            fx.draw(BallFx.SPARKS, m, color, r, (float) now, (float) (sp[0] * 3.1 + sp[1] * 1.7));
        }
    }

    /** Éclats et poussière des murs qui viennent de tomber. */
    private void renderCollapses(Camera cam) {
        double now = Timer.getTime();
        Vector4f color = new Vector4f(1, 1, 1, 1);
        for (java.util.Iterator<double[]> it = collapses.iterator(); it.hasNext(); ) {
            double[] c = it.next();
            float r = (float) ((now - c[2]) / COLLAPSE_DURATION);
            if (r >= 1) {
                it.remove();
                continue;
            }
            Matrix4f m = cam.getProjection(effectMatrix).mul(world);
            m.translate((float) c[0] * 2, (float) -c[1] * 2, 0).scale(3.2f);
            fx.draw(BallFx.DEBRIS, m, color, r, (float) now, (float) (c[0] * 13 + c[1] * 7));
        }
    }

    /**
     * Met les tuiles de mur visibles en accord avec les murs de la simulation (achat, destruction), et
     * relève pour le rendu, dans {@link #cellData}, le genre de chaque tuile visible, les PV des murs,
     * l'éclat de leur dernier coup et le type de zone.
     */
    private void syncWallTiles(int posX, int posY) {
        double now = Timer.getTime();
        int n = viewX * viewY;
        if (cellData == null || cellData.capacity() < n * 4) {
            cellData = BufferUtils.createByteBuffer(n * 4);
        }
        cellData.clear();
        shakingCount = 0;
        synchronized (simulation) {
            if (wallHp.length != width * height) {
                // la carte vient de grandir : on repart d'un relevé vide
                wallHp = new int[width * height];
                wallHit = new double[width * height];
                Arrays.fill(wallHit, Double.NEGATIVE_INFINITY);
            }
            WallGrid walls = simulation.getWalls();
            // rangée par rangée, dans l'ordre des texels
            for (int j = 0; j < viewY; j++) {
                for (int i = 0; i < viewX; i++) {
                    int tx = i - posX - (viewX / 2) + 1;
                    int ty = j + posY - (viewY / 2);
                    int hp = 0;
                    int zone = 0;
                    float flash = 0;
                    if (isInside(tx, ty)) {
                        boolean wall = walls.isWall(tx, ty);
                        Tile t = getTile(tx, ty);
                        if (wall && t != Tile.zoneTile) {
                            setTile(Tile.zoneTile, tx, ty);
                        } else if (!wall && t == Tile.zoneTile) {
                            setTile(Tile.backgroundTile, tx, ty);
                        }
                        int key = tx + ty * width;
                        if (wall) {
                            hp = walls.hp(tx, ty);
                            int before = wallHp[key];
                            wallHp[key] = hp;
                            if (before > 0 && hp < before) {
                                wallHit[key] = now;
                                wallStruck(tx, ty, now);
                            }
                            flash = (float) Math.max(0, 1 - (now - wallHit[key]) / HIT_FLASH);
                        } else {
                            if (wallHp[key] > 0) {
                                // le mur vient de tomber : éclats et poussière
                                wallHp[key] = 0;
                                wallHit[key] = Double.NEGATIVE_INFINITY;
                                collapses.add(new double[] {tx, ty, now});
                            }
                            simulation.zone.Zone z = simulation.getZoneManager().zoneAt(tx, ty);
                            zone = z == null ? 0 : zoneIndex(z.getType());
                        }
                    }
                    // même lecture que l'ancien rendu tuile par tuile, y compris hors de la carte
                    Tile t = getTile(tx, ty);
                    int kind = t == null ? 0 : t == Tile.zoneTile ? 2 : 1;
                    if (kind == 2 && flash > 0) {
                        if (shakingCount + 3 > shaking.length) {
                            shaking = Arrays.copyOf(shaking, shaking.length * 2);
                        }
                        shaking[shakingCount++] = tx;
                        shaking[shakingCount++] = ty;
                        shaking[shakingCount++] = hp;
                    }
                    cellData.put((byte) kind);
                    cellData.put((byte) zone);
                    cellData.put((byte) Math.min(255, hp));
                    cellData.put((byte) Math.round(flash * 255));
                }
            }
        }
        cellData.flip();
    }

    /** Numéro du type de zone lu par ground.fs (0 = hors zone). */
    private static int zoneIndex(ZoneType t) {
        if (t == null) {
            return 0;
        }
        switch (t) {
            case GENERATION:
                return 1;
            case REGENERATION:
                return 2;
            case YELLOW:
                return 3;
            case RED_GENERATION:
            default:
                return 4;
        }
    }

    /** Envoie l'état des tuiles visibles à la texture lue par le shader du sol. */
    private void uploadCells() {
        if (cellTexture == 0) {
            cellTexture = glGenTextures();
        }
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, cellTexture);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        if (cellTexWidth != viewX || cellTexHeight != viewY) {
            cellTexWidth = viewX;
            cellTexHeight = viewY;
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexImage2D(
                    GL_TEXTURE_2D, 0, GL_RGBA, viewX, viewY, 0, GL_RGBA, GL_UNSIGNED_BYTE, cellData);
        } else {
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, viewX, viewY, GL_RGBA, GL_UNSIGNED_BYTE, cellData);
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
    }

    public void calculateView(NewWindow window) {
        viewX = (window.getWidth() / (scale * 2)) + 4;
        viewY = (window.getHeight() / (scale * 2)) + 4;
    }

    public Matrix4f getWorldMatrix4f() {
        return world;
    }

    /**
     * Returns the tile on which the player clicked regardless of where the camera is positioned
     *
     * @param camera The camera object which must be used as reference for placement
     * @param window The window (which the player clicks onto) in which the tile must be placed
     * @return The coordinates of the tile the player clicked onto
     */
    public Vector3f getMousePositionOnWorld(Camera camera, NewWindow window) {

        /*
         * The horizontal position of the Top-left corner of the camera in the world
         *
         * Obtained by subtracting half of the width of the window to position of the center of the window
         */
        float cameraPosX = camera.getPosition().x + (window.getWidth() / 2);

        /*
         * The vertical position of the Top-left corner of the camera in the world
         *
         * Obtained by subtracting half of the height of the window to position of the center of the window
         */
        float cameraPosY = camera.getPosition().y - (window.getHeight() / 2);

        /**
         * The horizontal coordinate of the mouse click location on the whole map
         *
         * <p>Obtained by adding (the camera position) to (the mouse click position relative to the
         * window)
         */
        float clickPosX = (-window.getMousePosition()[0] + cameraPosX);

        /**
         * The vertical coordinate of the mouse click location on the whole map
         *
         * <p>Obtained by adding (the camera position) to (the mouse click position relative to the
         * window)
         */
        float clickPosY = (window.getMousePosition()[1] + cameraPosY);

        /** Scale coordinates to fit zoom level */
        float scaledPosX = clickPosX / (scale * 2);
        float scaledPosY = clickPosY / (scale * 2);

        /** Round coordinates to obtain integer values */
        int mousePositionOnWorldX = Math.round(scaledPosX);
        int mousePositionOnWorldY = Math.round(scaledPosY);

        DebugLogger.print(
                DebugType.MOUSE,
                "X MOUSE : "
                        + mousePositionOnWorldX
                        + " ; Y MOUSE : "
                        + mousePositionOnWorldY
                        + "\n"
                        + "X CAMERA : "
                        + cameraPosX
                        + " ; Y CAMERA : "
                        + cameraPosY);

        return new Vector3f(mousePositionOnWorldX, mousePositionOnWorldY, 0);
    }

    // render Tiles
    public void render(TileRenderer render, Shader shader, Camera cam) {
        int posX = (int) cam.getPosition().x / (scale * 2);
        int posY = (int) cam.getPosition().y / (scale * 2);

        long groundStart = FrameStats.now();
        syncWallTiles(posX, posY);
        if (groundShader == null) {
            groundShader = new Shader("ground"); // le contexte OpenGL n'existe que sur ce thread
        }
        uploadCells();
        groundShader.bind();
        groundShader.setUniform("cells", 0);
        groundShader.setUniform("maxHp", (float) WallGrid.WALL_MAX_HP);
        groundShader.setUniform("solo", soloUniform.set(0, 0, 0, 0));
        // un seul carré couvre toutes les tuiles visibles, de (tx0, ty0) en haut à gauche
        int tx0 = -posX - (viewX / 2) + 1;
        int ty0 = posY - (viewY / 2);
        groundShader.setUniform("area", areaUniform.set(tx0, ty0, viewX, viewY));
        render.renderArea(tx0, ty0, viewX, viewY, groundShader, world, cam);
        // les murs frappés tremblent un instant : redessinés seuls, décalés, par-dessus
        double now = Timer.getTime();
        for (int s = 0; s < shakingCount; s += 3) {
            int tx = shaking[s];
            int ty = shaking[s + 1];
            int key = tx + ty * width;
            float flash =
                    key >= 0 && key < wallHit.length
                            ? (float) Math.max(0, 1 - (now - wallHit[key]) / HIT_FLASH)
                            : 0;
            groundShader.setUniform(
                    "solo", soloUniform.set(tx, ty, 1, shaking[s + 2] / (float) WallGrid.WALL_MAX_HP));
            groundShader.setUniform("soloHit", flash);
            float ox = WALL_SHAKE * flash * (float) Math.sin(now * 90 + tx);
            float oy = WALL_SHAKE * flash * (float) Math.cos(now * 70 + ty);
            render.renderCell(tx, -ty, ox, oy, groundShader, world, cam);
        }
        groundShader.setUniform("solo", soloUniform.set(0, 0, 0, 0));
        FrameStats.add(FrameStats.GROUND, groundStart);
        long ballsStart = FrameStats.now();

        // la simulation avance sur le thread du moteur : on copie son état sous verrou, puis on dessine
        List<Entity> snapshot;
        long lockStart = FrameStats.now();
        synchronized (simulation) {
            FrameStats.add(FrameStats.LOCK, lockStart);
            syncEntities();
            // les cadavres effacés n'ont plus besoin de vue
            views.values().removeIf(e -> e.isGone() && e != entity);
            snapshot = new ArrayList<>(views.values());
        }
        if (fx == null) {
            fx = new BallFx(); // le contexte OpenGL n'existe que sur le thread de rendu
        }
        for (Entity e : snapshot) {
            e.prepareFrame(cam, this);
        }
        renderCollapses(cam);
        // ombres sous toutes les boules, puis les boules, puis les effets par-dessus
        for (Entity e : snapshot) {
            e.renderShadow(fx, cam, this);
        }
        for (Entity e : snapshot) {
            e.render(shader, cam, this);
        }
        for (Entity e : snapshot) {
            e.renderOverlay(fx, cam, this);
        }
        renderSparks(cam);
        FrameStats.add(FrameStats.BALLS, ballsStart);
    }

    /** Contrôle manuel des entités (flèches), non utilisé par la boucle principale. */
    public void update(float delta, NewWindow window, Camera camera) {
        List<Entity> entities = new ArrayList<Entity>(views.values());
        for (Entity e : entities) {
            e.update(delta, window, camera, this);
        }
        // collision between tiles and entities
        for (int i = 0; i < entities.size(); i++) {
            entities.get(i).collideWithTiles(this);
            for (int j = i + 1; j < entities.size(); j++) {
                entities.get(i).collideWithEntity(entities.get(j));
            }
            entities.get(i).collideWithTiles(this);
        }
    }

    // to avoid going out the map
    public void correctCamera(Camera camera, NewWindow window) {
        Vector3f pos = camera.getPosition();

        int w = -width * scale * 2;
        int h = height * scale * 2;

        if (pos.x > -(window.getWidth() / 2) + scale) {
            pos.x = -(window.getWidth() / 2) + scale;
        }
        if (pos.x < w + (window.getWidth() / 2) + scale) {
            pos.x = w + (window.getWidth() / 2) + scale;
        }
        if (pos.y < (window.getHeight() / 2) - scale) {
            pos.y = (window).getHeight() / 2 - scale;
        }
        if (pos.y > h - (window.getHeight() / 2) - scale) {
            pos.y = h - (window.getHeight() / 2) - scale;
        }
    }

    /** Agrandit la carte quand une boule en sort par la droite ou par le bas. */
    public void correctMapSize(NewWindow window) {
        boolean log = DebugLogger.enabled(DebugType.ENTITIES);
        for (Ball b : simulation.getBalls()) {
            if (log) {
                DebugLogger.print(DebugType.ENTITIES, "X : " + b.getX() + " ; Y : " + b.getY());
            }
            if (b.getX() > width * 2) {
                DebugLogger.print(DebugType.RESIZE, "RIGHT : " + b.getX() + " ; " + width);
                this.width += RESIZE_COEF;
                this.height += RESIZE_COEF;
                repaintTiles();
            }
            if (b.getY() < -height * 2) {
                DebugLogger.print(DebugType.RESIZE, "DOWN : " + b.getY() + " ; " + height);
                this.width += RESIZE_COEF;
                this.height += RESIZE_COEF;
                repaintTiles();
            }
        }
    }

    /** repaint tiles */
    public void repaintTiles() {
        byte[] tilesBis = this.tiles;
        this.tiles = new byte[width * height];
        setBoundingBoxes();
        for (int y = RESIZE_COEF; y < height - RESIZE_COEF; y++) {
            for (int x = RESIZE_COEF; x < width - RESIZE_COEF; x++) {
                setTile(
                        Tile.tiles[tilesBis[(x - RESIZE_COEF) + (y - RESIZE_COEF) * (width - RESIZE_COEF)]],
                        x - RESIZE_COEF,
                        y - RESIZE_COEF);
            }
        }
    }

    /**
     * set a tile at a specific position
     *
     * @param tile tile to set
     * @param x x position
     * @param y y position
     */
    public void setTile(Tile tile, int x, int y) {
        tiles[x + y * width] = tile.getId();
        if (tile.isSolid()) {
            boudingBoxes[x + y * width] = new AABB(new Vector2f(x * 2, -y * 2), new Vector2f(1, 1));
        } else {
            boudingBoxes[x + y * width] = null;
        }
    }

    /** set bounding boxes */
    private void setBoundingBoxes() {
        boudingBoxes = new AABB[width * height];
    }

    /**
     * get the tile at a specific position
     *
     * @param x x position
     * @param y y position
     * @return tile at the specific position
     */
    public Tile getTile(int x, int y) {
        try {
            return Tile.tiles[tiles[x + y * width]];
        } catch (ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    /**
     * get the tile bounding box at a specific position
     *
     * @param x x position
     * @param y y position
     * @return tile bounding box at the specific position
     */
    public AABB getTileBoundingBox(int x, int y) {
        try {
            return boudingBoxes[x + y * width];
        } catch (ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    /**
     * get the world scale
     *
     * @return world scale
     */
    public int getScale() {
        return scale;
    }

    /**
     * set the world scale (zoom in or zoom out)
     *
     * @param coef coef to add to the scale
     * @param window window
     * @param camera camera
     */
    public void setScale(int coef, NewWindow window, Camera camera) {
        if (scale + coef >= 16) {
            this.scale += coef;
            this.world = new Matrix4f().setTranslation(new Vector3f());
            this.world.scale(scale);
            // zoom centré sur l'écran : la caméra ne bouge plus (correctif de zoomFix)
        }
    }

    /**
     * get the entity display
     *
     * @return entity display
     */
    public Entity getEntityDisplay() {
        return entity;
    }
}
