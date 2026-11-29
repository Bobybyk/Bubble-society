package render;

import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads and manages all textures used in the game
 *
 * <p>All frames of an animation named CHARACTER_MOVING must be put under the folder
 * resources/textures/character/moving
 */
public class TextureManager {

    private static final Logger LOG = LoggerFactory.getLogger("society.render");

    private static Texture[][] textures = new Texture[TextureName.values().length][];

    /** Initializes the texture bank and loads all textures into memory */
    public static void init() {
        // premier appel OpenGL du jeu : on note sur quoi le rendu tourne
        LOG.info(
                "OpenGL {} sur {} ({})",
                GL11.glGetString(GL11.GL_VERSION),
                GL11.glGetString(GL11.GL_RENDERER),
                GL11.glGetString(GL11.GL_VENDOR));
        int loaded = 0;

        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        for (int i = 0; i < TextureName.values().length; i++) {
            // CHARACTER_MOVING -> textures/character/moving/
            String path = "";
            for (String s : TextureName.values()[i].name().split("_")) {
                path += s.toLowerCase() + "/";
            }

            // images numérotées 0.png, 1.png... : on les compte en les cherchant une à une, ce qui
            // marche aussi depuis un jar (lister le dossier n'y est pas possible)
            int count = 0;
            while (loader.getResource("textures/" + path + count + ".png") != null) {
                count++;
            }
            if (count == 0) {
                LOG.error("Aucune image pour la texture {} (textures/{})", TextureName.values()[i], path);
            }

            textures[i] = new Texture[count];
            for (int j = 0; j < count; j++) {
                textures[i][j] = new Texture(path + j + ".png");
            }
            loaded += count;
        }
        LOG.debug("{} images chargées pour {} textures", loaded, TextureName.values().length);
    }

    /**
     * Retrieves a texture via its name
     *
     * @param name The name of the texture wanted
     * @return The requested texture
     */
    public static Texture[] getTexture(TextureName name) {

        return textures[name.ordinal()];
    }
}
