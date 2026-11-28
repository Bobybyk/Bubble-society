package render;

import assets.Assets;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Effets procéduraux autour des boules (ombre, anneau de PV, bouclier, ondes, halo). Ils sont
 * calculés dans le shader fx, sans texture, et dessinés sur le même carré que les boules.
 */
public class BallFx {
    public static final int SHADOW = 0;
    public static final int HP_RING = 1;
    public static final int SHIELD = 2;
    public static final int WAVE = 3;
    public static final int SICK_AURA = 4;
<<<<<<< HEAD
    public static final int DEBRIS = 5;
=======
>>>>>>> origin/claude/project-thread-9cqvs1

    private final Shader shader = new Shader("fx");
    private final Vector4f params = new Vector4f();

    /**
     * Dessine un effet.
     *
     * @param mode un des modes ci-dessus
     * @param projection matrice complète (caméra, monde, position, taille)
     * @param color couleur, a = opacité
     * @param value PV restants (0 à 1) ou avancement de l'onde (0 à 1)
     * @param time temps en secondes, pour les effets animés
     */
    public void draw(int mode, Matrix4f projection, Vector4f color, float value, float time) {
<<<<<<< HEAD
        draw(mode, projection, color, value, time, 0);
    }

    /** Comme draw, avec une graine pour varier les effets aléatoires (éclats). */
    public void draw(
            int mode, Matrix4f projection, Vector4f color, float value, float time, float seed) {
=======
>>>>>>> origin/claude/project-thread-9cqvs1
        shader.bind();
        shader.setUniform("mode", mode);
        shader.setUniform("projection", projection);
        shader.setUniform("color", color);
<<<<<<< HEAD
        shader.setUniform("params", params.set(value, time, seed, 0));
=======
        shader.setUniform("params", params.set(value, time, 0, 0));
>>>>>>> origin/claude/project-thread-9cqvs1
        Assets.getModel().render();
    }
}
