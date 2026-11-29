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

import application.debug.DebugLogger;
import application.debug.DebugType;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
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
    /** PV des murs (0 à 1) et type de zone des tuiles visibles, relevés sous le verrou */
    private float[] cellHp;
    private ZoneType[] cellZone;
    /** PV des murs vus à l'image précédente, pour repérer les coups et les effondrements */
    private final HashMap<Long, Integer> wallHp = new HashMap<>();
    /** moment du dernier coup reçu par chaque mur */
    private final HashMap<Long, Double> wallHit = new HashMap<>();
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
            org.slf4j.LoggerFactory.getLogger("society.simulation")
                    .info(
                            "Niveau {} chargé : {} x {} tuiles, {} boules, {} zones",
                            world,
                            width,
                            height,
                            simulation.getBalls().size(),
                            simulation.getZoneManager().zones().size());
        } catch (IOException | IllegalArgumentException e) {
            // IllegalArgumentException : image absente (ImageIO.read(null))
            throw new IllegalStateException("Impossible de charger le niveau " + world, e);
        }
    }

    // ------------------------------------------------------------------ simulation -> vue

    @Override
    public void onSpawned(Ball ball) {
        views.put(ball, createView(ball));
    }

    @Override
    public void onConverted(Ball ball, Faction from) {
        Entity old = views.get(ball);
        Entity converted = createView(ball);
        converted.markConverted(ball.getFaction());
        if (old == entity) {
            entity = converted;
        }
        views.put(ball, converted);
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
            Matrix4f m = cam.getProjection().mul(world);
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
            Matrix4f m = cam.getProjection().mul(world);
            m.translate((float) c[0] * 2, (float) -c[1] * 2, 0).scale(3.2f);
            fx.draw(BallFx.DEBRIS, m, color, r, (float) now, (float) (c[0] * 13 + c[1] * 7));
        }
    }

    /**
     * Met les tuiles de mur visibles en accord avec les murs de la simulation (achat, destruction), et
     * relève pour le rendu les PV des murs et le type de zone de chaque tuile visible.
     */
    private void syncWallTiles(int posX, int posY) {
        double now = Timer.getTime();
        int n = viewX * viewY;
        if (cellHp == null || cellHp.length != n) {
            cellHp = new float[n];
            cellZone = new ZoneType[n];
        }
        synchronized (simulation) {
            for (int i = 0; i < viewX; i++) {
                for (int j = 0; j < viewY; j++) {
                    int tx = i - posX - (viewX / 2) + 1;
                    int ty = j + posY - (viewY / 2);
                    int k = i + j * viewX;
                    cellHp[k] = 0;
                    cellZone[k] = null;
                    if (!isInside(tx, ty)) {
                        continue;
                    }
                    boolean wall = simulation.getWalls().isWall(tx, ty);
                    Tile t = getTile(tx, ty);
                    if (wall && t != Tile.zoneTile) {
                        setTile(Tile.zoneTile, tx, ty);
                    } else if (!wall && t == Tile.zoneTile) {
                        setTile(Tile.backgroundTile, tx, ty);
                    }
                    long key = ((long) tx << 32) ^ (ty & 0xffffffffL);
                    if (wall) {
                        int hp = simulation.getWalls().hp(tx, ty);
                        Integer before = wallHp.put(key, hp);
                        if (before != null && hp < before) {
                            wallHit.put(key, now);
                            wallStruck(tx, ty, now);
                        }
                        cellHp[k] = hp / (float) WallGrid.WALL_MAX_HP;
                    } else {
                        if (wallHp.remove(key) != null) {
                            // le mur vient de tomber : éclats et poussière
                            wallHit.remove(key);
                            collapses.add(new double[] {tx, ty, now});
                        }
                        simulation.zone.Zone z = simulation.getZoneManager().zoneAt(tx, ty);
                        cellZone[k] = z == null ? null : z.getType();
                    }
                }
            }
        }
    }

    /** Couleur du sol d'une zone selon son type (mêmes teintes que la surimpression de l'interface). */
    private static Vector4f zoneColor(ZoneType t, Vector4f out) {
        if (t == null) {
            return out.set(0, 0, 0, 0);
        }
        switch (t) {
            case GENERATION:
                return out.set(0.35f, 0.6f, 1f, 1f);
            case REGENERATION:
                return out.set(0.4f, 0.85f, 0.45f, 1f);
            case YELLOW:
                return out.set(1f, 0.85f, 0.3f, 1f);
            case RED_GENERATION:
            default:
                return out.set(0.95f, 0.35f, 0.3f, 1f);
        }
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

        syncWallTiles(posX, posY);
        if (groundShader == null) {
            groundShader = new Shader("ground"); // le contexte OpenGL n'existe que sur ce thread
        }
        groundShader.bind();
        double now = Timer.getTime();
        Vector4f cellUniform = new Vector4f();
        Vector4f zoneUniform = new Vector4f();
        Vector4f hitUniform = new Vector4f();
        for (int i = 0; i < viewX; i++) {
            for (int j = 0; j < viewY; j++) {
                int tx = i - posX - (viewX / 2) + 1;
                int ty = j + posY - (viewY / 2);
                Tile t = getTile(tx, ty);
                if (t != null) {
                    int k = i + j * viewX;
                    boolean wall = t == Tile.zoneTile;
                    groundShader.setUniform("cell", cellUniform.set(tx, ty, wall ? 1 : 0, cellHp[k]));
                    float flash = 0;
                    if (wall) {
                        Double h = wallHit.get(((long) tx << 32) ^ (ty & 0xffffffffL));
                        if (h != null) {
                            flash = (float) Math.max(0, 1 - (now - h) / HIT_FLASH);
                        }
                    }
                    groundShader.setUniform("hit", hitUniform.set(flash, 0, 0, 0));
                    groundShader.setUniform("zone", zoneColor(wall ? null : cellZone[k], zoneUniform));
                    if (flash > 0) {
                        // le mur frappé tremble un instant
                        float ox = WALL_SHAKE * flash * (float) Math.sin(now * 90 + tx);
                        float oy = WALL_SHAKE * flash * (float) Math.cos(now * 70 + ty);
                        render.renderCell(tx, -ty, ox, oy, groundShader, world, cam);
                    } else {
                        render.renderCell(tx, -ty, groundShader, world, cam);
                    }
                }
            }
        }

        // la simulation avance sur le thread du moteur : on copie son état sous verrou, puis on dessine
        List<Entity> snapshot;
        synchronized (simulation) {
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
        for (Ball b : simulation.getBalls()) {
            DebugLogger.print(DebugType.ENTITIES, "X : " + b.getX() + " ; Y : " + b.getY());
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
