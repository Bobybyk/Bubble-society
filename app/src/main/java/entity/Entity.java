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
package entity;

import assets.Assets;
import collision.AABB;
import collision.Collision;
import io.NewWindow;
import java.util.HashMap;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import io.Timer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import org.lwjgl.glfw.GLFW;
import render.Animation;
import render.BallFx;
import render.Camera;
import render.Shader;
import simulation.Ball;
import simulation.Faction;
import simulation.Simulation;
import simulation.behavior.BallState;
import world.World;

public abstract class Entity {
    /** id de l'animation de l'entité qui ne bouge pas */
    public static final int ANIM_IDLE = 0;
    /** id de l'Animation de l'entité qui bouge */
    public static final int ANIM_MOVE = 1;
    /** id de l'Animation de l'entité qui meurt */
    public static final int ANIM_DYING = 2;
    /** id de l'Animation de l'entité qui est morte */
    public static final int ANIM_DEAD = 3;
    /** id de l'Animation de l'entité qui est en train de se convertir */
    public static final int ANIM_CONVERSION = 4;
    /** id de l'Nombre d'animations */
    public static final int ANIM_SIZE = 5;

    /** Liste des animations */
    protected HashMap<Integer, Animation> animationBindId = new HashMap<Integer, Animation>();
    /** Animation de l'entité qui ne bouge pas */
    protected Animation idle;
    /** Animation de l'entité qui bouge */
    protected Animation movment;
    /** Animation de l'entité qui meurt */
    protected Animation dying;
    /** Animation de l'entité qui est morte */
    protected Animation dead;
    /** Animation de l'entité qui est en train de se convertir */
    protected Animation conversion;

    /** bounding boxes of the entity */
    protected AABB boudingBoxes;
    /** animations of the entity */
    protected Animation[] animations;
    /** transform of the entity */
    protected Transform transform;
    /** index of the animation to use */
    private int useAnimation;

    private boolean cameraOnWorker;


    /**
     * @param maxAnimations maximum number of animations
     * @param transform transform of the entity
     */
    public Entity(int maxAnimations, Transform transform) {
        this.animations = new Animation[maxAnimations];
        this.transform = transform;
        this.useAnimation = 0;
        this.boudingBoxes =
                new AABB(
                        new Vector2f(transform.pos.x, transform.pos.y),
                        new Vector2f(transform.scale.x, transform.scale.y));
    }

    /**
     * @param index index of the animation
     * @param animation animation to set
     */
    protected void setAnimation(int index, Animation animation) {
        animations[index] = animation;
    }

    /**
     * @param index index of the animation
     */
    public void useAnimation(int index) {
        this.useAnimation = index;
    }

    /**
     * permet de déplacer l'entité dans une direction donnée
     *
     * @param direction direction to move
     */
    public void move(Vector2f direction) {
        transform.pos.add(new Vector3f(direction, 0));
        boudingBoxes.getCenter().set(transform.pos.x, transform.pos.y);
    }

    /**
     * permet de gérer les collisions avec les tiles
     *
     * @param world world to collide with
     */
    public void collideWithTiles(World world) {
        // set hitboxe : 5*5 around
        AABB[] boxes = new AABB[25];
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                boxes[i + j * 5] =
                        world.getTileBoundingBox(
                                (int) (((transform.pos.x / 2) + 0.5f) - (5 / 2)) + i,
                                (int) (((-transform.pos.y / 2) + 0.5f) - (5 / 2)) + j);
            }
        }

        // START OF UNCLIPING SYSTEM
        AABB box = null;
        for (int i = 0; i < boxes.length; i++) {
            if (boxes[i] != null) {
                if (box == null) {
                    box = boxes[i];
                }
                Vector2f length1 = box.getCenter().sub(transform.pos.x, transform.pos.y, new Vector2f());
                Vector2f length2 =
                        boxes[i].getCenter().sub(transform.pos.x, transform.pos.y, new Vector2f());

                if (length1.lengthSquared() > length2.lengthSquared()) {
                    box = boxes[i];
                }
            }
        }
        if (box != null) {
            Collision data = boudingBoxes.getCollision(box);
            if (data.isIntersecting) {
                boudingBoxes.correctPosition(box, data);
                transform.pos.set(boudingBoxes.getCenter(), 0);
            }

            for (int i = 0; i < boxes.length; i++) {
                if (boxes[i] != null) {
                    if (box == null) {
                        box = boxes[i];
                    }
                    Vector2f length1 = box.getCenter().sub(transform.pos.x, transform.pos.y, new Vector2f());
                    Vector2f length2 =
                            boxes[i].getCenter().sub(transform.pos.x, transform.pos.y, new Vector2f());

                    if (length1.lengthSquared() > length2.lengthSquared()) {
                        box = boxes[i];
                    }
                }
            }
            data = boudingBoxes.getCollision(box);
            if (data.isIntersecting) {
                boudingBoxes.correctPosition(box, data);
                transform.pos.set(boudingBoxes.getCenter(), 0);
            }
        } // END OF UNCLIPING SYSTEM
    }

    /**
     * permet de déplacer l'entité avec les touches du clavier
     *
     * @param delta
     * @param window
     * @param camera
     * @param world
     */
    public void update(float delta, NewWindow window, Camera camera, World world) {
        Vector2f movement = new Vector2f();

        if (window.getInput().isKeyDown(GLFW.GLFW_KEY_LEFT)) {
            movement.add(-20 * delta, 0);
        }
        if (window.getInput().isKeyDown(GLFW.GLFW_KEY_RIGHT)) {
            movement.add(20 * delta, 0);
        }
        if (window.getInput().isKeyDown(GLFW.GLFW_KEY_UP)) {
            movement.add(0, 20 * delta);
        }
        if (window.getInput().isKeyDown(GLFW.GLFW_KEY_DOWN)) {
            movement.add(0, -20 * delta);
        }

        move(movement);

        if (movement.x != 0 || movement.y != 0) {
            useAnimation(ANIM_MOVE);
        } else {
            useAnimation(ANIM_IDLE);
        }

        followWorker(world, camera);
    }

    /**
     * permet de suivre l'entité avec la caméra
     *
     * @param world
     * @param camera
     */
    public void followWorker(World world, Camera camera) {
        if (cameraOnWorker) {
            camera.getPosition().lerp(transform.pos.mul(-world.getScale(), new Vector3f()), 0.01f);
        }
    }

    /** permet de changer le mode de la caméra (suivre ou non l'entité) */
    public void changeCameraMod() {
        if (cameraOnWorker) {
            cameraOnWorker = false;
        } else {
            cameraOnWorker = true;
        }
    }



    /** change l'animation de l'entité en fonction de son état de vie */
    public void deathUpdate() {
        if (dying.hasMadeACycle()) {
            useAnimation(ANIM_DEAD);
        } else {
            useAnimation(ANIM_DYING);
        }
    }

    /** change l'animation de l'entité en fonction de son état de conversion */
    public void conversionUpdate() {
        // les insurgés n'ont pas d'animation de conversion
        if (animations[ANIM_CONVERSION] != null) {
            useAnimation(ANIM_CONVERSION);
        }
    }

    // ------------------------------------------------------------------ état visuel

    /** durée de l'apparition (la boule gonfle avec un léger rebond) */
    private static final double POP_DURATION = 0.35;
    /** durée d'un éclair de couleur */
    private static final double FLASH_DURATION = 0.25;
    /** durée d'une onde */
    private static final double WAVE_DURATION = 0.6;
    /** un cadavre reste visible ce temps-là, puis s'efface en FADE_DURATION */
    private static final double CORPSE_DURATION = 2.5;
    private static final double FADE_DURATION = 1.5;
    /** durée d'une conversion, en secondes (voir Simulation.CONVERSION_TICKS) */
    private static final double CONVERSION_DURATION =
            (double) Simulation.CONVERSION_TICKS / Simulation.TICKS_PER_SECOND;
    /** étirement maximal d'une boule en mouvement */
    private static final float MAX_STRETCH = 0.1f;

    private static final Random RANDOM = new Random();
    private static final Vector4f NO_TINT = new Vector4f(0, 0, 0, 0);

    private final Vector4f tint = new Vector4f(NO_TINT);
    /** décalage de phase, pour que les boules ne respirent pas toutes en même temps */
    private final float phase = RANDOM.nextFloat() * 6.28f;
    private final double birthTime = Timer.getTime();
    private boolean popIn = true;

    private Faction faction = Faction.BLUE;
    private float hpRatio = 1f;
    private int lastHp = -1;
    /** moment du dernier coup reçu, pour montrer les PV un instant */
    private double hpChange = -10;
    private double lastHeal = -10;
    private boolean alive = true;
    private double deathTime = -1;
    private double conversionStart = -1;

    // vitesse lissée, calculée d'une synchro à l'autre
    private double lastSync = -1;
    private float lastX;
    private float lastY;
    private float vx;
    private float vy;

    private final Vector4f flashColor = new Vector4f();
    private double flashStart = -1;
    private float flashStrength;

    /** durée d'un coup porté (élan vers la cible puis retour) */
    private static final double LUNGE_DURATION = 0.3;
    /** distance de l'élan, en unités du monde */
    private static final float LUNGE_DISTANCE = 1.2f;
    private double lungeStart = -1;
    private float lungeX;
    private float lungeY;
    /** rouge qui assiège une zone sans bouger : elle trépigne */
    private boolean agitated;
    /** la boule vient de prendre un coup (lu puis remis à faux par le monde) */
    private boolean justHit;

    /** ondes en cours : {début, r, g, b, taille} */
    private final List<float[]> waves = new ArrayList<>();

    // valeurs calculées à chaque image par prepareFrame
    private double now;
    private float opacity = 1f;
    private float brightness = 1f;
    private final Matrix4f body = new Matrix4f();
    /** matrices de travail du rendu, réutilisées d'une image à l'autre (thread de rendu seulement) */
    private static final Matrix4f FX_BASE = new Matrix4f();
    private static final Matrix4f FX_MATRIX = new Matrix4f();
    private final Vector4f fxColor = new Vector4f();
    private final Vector4f flashUniform = new Vector4f();
    private final Vector4f lookUniform = new Vector4f();

    /** Teinte la texture (boules vertes et jaunes, qui réutilisent la texture des bleues). */
    public void setTint(float r, float g, float b, float strength) {
        tint.set(r, g, b, strength);
    }

    /**
     * Cette vue remplace celle d'une boule qui vient de changer de couleur : pas d'apparition, mais une
     * onde et un éclair de sa nouvelle couleur.
     */
    public void markConverted(Faction to) {
        popIn = false;
        float[] c = factionColor(to);
        addWave(c[0], c[1], c[2], 3.2f);
        flash(c[0], c[1], c[2], 0.9f);
    }

    /**
     * La boule porte un coup : elle s'élance vers la cible puis revient à sa place.
     *
     * @param tx position x visée (monde)
     * @param ty position y visée (monde)
     */
    public void lunge(float tx, float ty) {
        float dx = tx - transform.pos.x;
        float dy = ty - transform.pos.y;
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        if (d < 1e-4f) {
            return;
        }
        lungeX = dx / d;
        lungeY = dy / d;
        lungeStart = Timer.getTime();
    }

    /** @return true si la boule a pris un coup depuis le dernier appel */
    public boolean consumeHit() {
        boolean h = justHit;
        justHit = false;
        return h;
    }

    /** @return true quand le cadavre s'est complètement effacé et que la vue peut être oubliée */
    public boolean isGone() {
        return deathTime >= 0 && Timer.getTime() - deathTime > CORPSE_DURATION + FADE_DURATION;
    }

    /**
     * Recopie l'état d'une boule de la simulation : position, animation, PV et événements visuels
     * (coup reçu, soin, mort, conversion). C'est le seul point où la vue lit la simulation.
     *
     * @param ball la boule représentée par cette entité
     */
    public void syncWith(Ball ball) {
        double t = Timer.getTime();
        float x = (float) ball.getX();
        float y = (float) ball.getY();
        if (lastSync < 0) {
            if (popIn) {
                float[] c = factionColor(ball.getFaction());
                addWave(c[0], c[1], c[2], 2.4f);
                flash(1f, 1f, 1f, 0.7f);
            }
        } else {
            float dt = (float) (t - lastSync);
            if (dt > 0) {
                float k = Math.min(1f, dt * 10f);
                vx += ((x - lastX) / dt - vx) * k;
                vy += ((y - lastY) / dt - vy) * k;
            }
        }
        lastSync = t;
        lastX = x;
        lastY = y;

        transform.pos.set(x, y, 0);
        boudingBoxes.getCenter().set(transform.pos.x, transform.pos.y);

        faction = ball.getFaction();
        agitated =
                ball.isAlive()
                        && faction == Faction.RED
                        && ball.getMind().state() == BallState.ATTACK_ZONE
                        && !ball.isMoving();
        int hp = ball.getHp();
        if (lastHp >= 0 && ball.isAlive()) {
            if (hp <= lastHp - 3) {
                flash(1f, 1f, 1f, 0.85f); // coup reçu
                hpChange = t;
                justHit = true;
            } else if (hp >= lastHp + 2 && t - lastHeal > 1.5) {
                flash(0.5f, 1f, 0.6f, 0.4f); // soin, au plus toutes les 1,5 s
                lastHeal = t;
            }
        }
        lastHp = hp;
        hpRatio = Math.max(0f, Math.min(1f, hp / (float) Ball.MAX_HP));

        if (alive && !ball.isAlive()) {
            alive = false;
            deathTime = t;
            addWave(0.25f, 0.25f, 0.3f, 2.6f);
        }
        if (ball.isConverting() && conversionStart < 0) {
            conversionStart = t;
        } else if (!ball.isConverting()) {
            conversionStart = -1;
        }

        if (!ball.isAlive()) {
            deathUpdate();
        } else if (ball.isConverting()) {
            conversionUpdate();
        } else {
            useAnimation(ball.isMoving() ? ANIM_MOVE : ANIM_IDLE);
        }
    }

    /**
     * permet de savoir si l'animation a fait un cycle
     *
     * @param id
     * @return true si l'animation a fait un cycle, false sinon
     */
    public boolean getCycle(int id) {
        return animationBindId.get(id).hasMadeACycle();
    }

    /**
     * Calcule la forme de la boule pour cette image : respiration, rebond d'apparition, étirement dans
     * le sens du mouvement, tremblement de conversion, effacement du cadavre. À appeler une fois par
     * image, avant les autres méthodes de rendu.
     */
    public void prepareFrame(Camera camera, World world) {
        now = Timer.getTime();
        float t = (float) now;

        float size = 1f;
        if (alive) {
            boolean sick = faction == Faction.GREEN;
            size += (sick ? 0.06f : 0.025f) * (float) Math.sin(t * (sick ? 4.5f : 2.2f) + phase);
        }
        if (popIn) {
            size *= easeOutBack((float) Math.min(1.0, (now - birthTime) / POP_DURATION));
        }

        float jx = 0;
        float jy = 0;
        brightness = 1f;
        if (conversionStart >= 0 && alive) {
            float p = (float) Math.min(1.0, (now - conversionStart) / CONVERSION_DURATION);
            jx = (RANDOM.nextFloat() - 0.5f) * 0.25f * p;
            jy = (RANDOM.nextFloat() - 0.5f) * 0.25f * p;
            brightness = 1f - 0.3f * p;
        }

        opacity = 1f;
        if (deathTime >= 0) {
            double fade = (now - deathTime - CORPSE_DURATION) / FADE_DURATION;
            opacity = (float) Math.max(0.001, 1.0 - Math.max(0.0, fade));
        }

        float speed = (float) Math.sqrt(vx * vx + vy * vy);
        float stretch = alive ? Math.min(MAX_STRETCH, speed * 0.02f) : 0f;
        float angle = speed > 0.01f ? (float) Math.atan2(vy, vx) : 0f;

        if (agitated) {
            // trépignement devant le mur
            jx += 0.07f * (float) Math.sin(t * 31 + phase);
            jy += 0.07f * (float) Math.sin(t * 23 + phase * 2);
        }
        if (lungeStart >= 0) {
            float p = (float) ((now - lungeStart) / LUNGE_DURATION);
            if (p >= 1f || !alive) {
                lungeStart = -1;
            } else {
                // élan rapide (30 % du temps) puis retour plus lent
                float k = p < 0.3f ? easeOut(p / 0.3f) : 1f - easeOut((p - 0.3f) / 0.7f);
                jx += lungeX * LUNGE_DISTANCE * k;
                jy += lungeY * LUNGE_DISTANCE * k;
                stretch = Math.max(stretch, 0.18f * k);
                angle = (float) Math.atan2(lungeY, lungeX);
            }
        }

        camera.getProjection(body).mul(world.getWorldMatrix4f());
        body.translate(transform.pos.x + jx, transform.pos.y + jy, 0)
                .rotateZ(angle)
                .scale(transform.scale.x * size * (1 + stretch), transform.scale.y * size * (1 - stretch), 1)
                .rotateZ(-angle);
    }

    /** Ombre portée, à dessiner sous toutes les boules. */
    public void renderShadow(BallFx fx, Camera camera, World world) {
        Matrix4f m = camera.getProjection(FX_MATRIX).mul(world.getWorldMatrix4f());
        float s = transform.scale.x;
        m.translate(transform.pos.x + 0.22f * s, transform.pos.y - 0.32f * s, 0)
                .scale(1.05f * s, 0.85f * s, 1);
        fx.draw(BallFx.SHADOW, m, fxColor.set(0.05f, 0.05f, 0.12f, 0.4f * opacity), 0, (float) now);
    }

    /** Effets au-dessus des boules : halo des vertes, bouclier des jaunes, PV, ondes. */
    public void renderOverlay(BallFx fx, Camera camera, World world) {
        float t = (float) now;
        Matrix4f base = camera.getProjection(FX_BASE).mul(world.getWorldMatrix4f());
        base.translate(transform.pos.x, transform.pos.y, 0);
        float s = transform.scale.x;
        Matrix4f m = FX_MATRIX;

        if (alive && faction == Faction.GREEN) {
            base.scale(1.7f * s, m);
            fx.draw(BallFx.SICK_AURA, m, fxColor.set(0.45f, 0.95f, 0.3f, 0.55f), phase, t + phase);
        }
        if (alive && faction == Faction.YELLOW) {
            base.scale(1.35f * s, m);
            fx.draw(BallFx.SHIELD, m, fxColor.set(1f, 0.85f, 0.25f, 0.95f), 0, t);
        }
        // les PV ne s'affichent que quand ils comptent : sous 30 %, ou juste après un coup
        if (alive && (hpRatio < 0.3f || now - hpChange < 1.2)) {
            base.scale(1.28f * s, m);
            fx.draw(BallFx.HP_RING, m, hpColor(hpRatio), hpRatio, t);
        }
        for (Iterator<float[]> it = waves.iterator(); it.hasNext(); ) {
            float[] w = it.next();
            float r = (float) ((now - w[0]) / WAVE_DURATION);
            if (r >= 1f) {
                it.remove();
                continue;
            }
            base.scale(w[4] * s, m);
            fx.draw(BallFx.WAVE, m, fxColor.set(w[1], w[2], w[3], 0.85f), easeOut(r), t);
        }
    }

    /**
     * permet de rendre graphiquement l'entité
     *
     * @param shader shader to use
     * @param camera camera to use
     * @param world world to use
     */
    public void render(Shader shader, Camera camera, World world) {
        shader.bind();
        shader.setUniform("sampler", 0);
        shader.setUniform("projection", body);
        animations[useAnimation].bind(0);
        shader.setUniform("tint", tint);

        float f = 0f;
        if (flashStart >= 0) {
            f = (float) (1.0 - (now - flashStart) / FLASH_DURATION);
            if (f <= 0) {
                flashStart = -1;
                f = 0;
            }
        }
        if (conversionStart >= 0 && alive) {
            // la boule s'assombrit en clignotant pendant la conversion
            float p = (float) Math.min(1.0, (now - conversionStart) / CONVERSION_DURATION);
            float c = p * (0.35f + 0.25f * (float) Math.sin(now * 18));
            if (c > f * flashStrength) {
                shader.setUniform("flash", flashUniform.set(0.35f, 0.1f, 0.4f, c));
            } else {
                shader.setUniform("flash", flashUniform.set(flashColor.x, flashColor.y, flashColor.z, f * flashStrength));
            }
        } else {
            shader.setUniform("flash", flashUniform.set(flashColor.x, flashColor.y, flashColor.z, f * flashStrength));
        }
        shader.setUniform("look", lookUniform.set(opacity, brightness, 0, 0));
        Assets.getModel().render();
        // le shader est partagé avec les tuiles : on remet les effets à zéro
        shader.setUniform("tint", NO_TINT);
        shader.setUniform("flash", NO_TINT);
        shader.setUniform("look", NO_TINT);
    }

    private void flash(float r, float g, float b, float strength) {
        flashColor.set(r, g, b, 1);
        flashStrength = strength;
        flashStart = Timer.getTime();
    }

    private void addWave(float r, float g, float b, float size) {
        waves.add(new float[] {(float) Timer.getTime(), r, g, b, size});
    }

    private Vector4f hpColor(float ratio) {
        // vert au-dessus de 60 %, jaune vers 35 %, rouge en dessous
        if (ratio > 0.6f) {
            return fxColor.set(0.35f, 0.9f, 0.45f, 0.9f);
        }
        if (ratio > 0.3f) {
            float k = (ratio - 0.3f) / 0.3f;
            return fxColor.set(1f - 0.65f * k, 0.75f + 0.15f * k, 0.25f + 0.2f * k, 0.9f);
        }
        float blink = 0.7f + 0.3f * (float) Math.sin(now * 10);
        return fxColor.set(1f, 0.25f, 0.2f, blink);
    }

    private static float[] factionColor(Faction f) {
        switch (f) {
            case RED:
                return new float[] {1f, 0.2f, 0.25f};
            case GREEN:
                return new float[] {0.4f, 1f, 0.35f};
            case YELLOW:
                return new float[] {1f, 0.85f, 0.2f};
            default:
                return new float[] {0.35f, 0.6f, 1f};
        }
    }

    private static float easeOutBack(float x) {
        float c1 = 1.70158f;
        float c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    private static float easeOut(float x) {
        return 1 - (1 - x) * (1 - x);
    }

    /**
     * @biref permet de gérer les collisions entre entités
     * @param entity entity to collide with
     */
    public void collideWithEntity(Entity entity) {
        Collision collision = boudingBoxes.getCollision(entity.boudingBoxes);
        if (collision.isIntersecting) {
            collision.distance.x /= 2;
            collision.distance.y /= 2;
            boudingBoxes.correctPosition(entity.boudingBoxes, collision);
            transform.pos.set(boudingBoxes.getCenter().x, boudingBoxes.getCenter().y, 0);
            entity.boudingBoxes.correctPosition(boudingBoxes, collision);
            entity.transform.pos.set(
                    entity.boudingBoxes.getCenter().x, entity.boudingBoxes.getCenter().y, 0);
        }
    }

    public Transform getTransform() {
        return transform;
    }

}
