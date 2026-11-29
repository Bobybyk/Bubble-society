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
package render;

import static org.lwjgl.opengl.GL20.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;

public class Shader {
    private int program;
    private int vertexShader; // vertices for shader
    private int fragmentShader; // colors/texture for shader

    /**
     * create a shader
     *
     * @param filename path to the shader
     */
    public Shader(String filename) {
        program = glCreateProgram();

        this.vertexShader = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(vertexShader, readFile(filename + ".vs"));
        glCompileShader(vertexShader);
        if (glGetShaderi(vertexShader, GL_COMPILE_STATUS) != 1) {
            throw new IllegalStateException(
                    "Shader " + filename + ".vs ne compile pas : " + glGetShaderInfoLog(vertexShader));
        }

        this.fragmentShader = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(fragmentShader, readFile(filename + ".fs"));
        glCompileShader(fragmentShader);
        if (glGetShaderi(fragmentShader, GL_COMPILE_STATUS) != 1) {
            throw new IllegalStateException(
                    "Shader " + filename + ".fs ne compile pas : " + glGetShaderInfoLog(fragmentShader));
        }

        glAttachShader(program, vertexShader);
        glAttachShader(program, fragmentShader);

        glBindAttribLocation(program, 0, "vertices");
        glBindAttribLocation(program, 1, "textures");

        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) != 1) {
            throw new IllegalStateException(
                    "Shader " + filename + " : édition de liens impossible : " + glGetProgramInfoLog(program));
        }
        glValidateProgram(program);
        if (glGetProgrami(program, GL_VALIDATE_STATUS) != 1) {
            throw new IllegalStateException(
                    "Shader " + filename + " invalide : " + glGetProgramInfoLog(program));
        }
    }

    /**
     * set a uniform value
     *
     * @param name uniform name
     * @param value uniform value
     */
    public void setUniform(String name, int value) {
        int gcLocation = glGetUniformLocation(program, name); // location in the graphic card
        if (gcLocation != -1) {
            glUniform1i(gcLocation, value);
        }
    }

    /**
     * set a uniform value
     *
     * @param name uniform name
     * @param value uniform value
     */
    public void setUniform(String uniformName, Vector4f value) {
        int gcLocation = glGetUniformLocation(program, uniformName); // location in the graphic card
        if (gcLocation != -1) {
            glUniform4f(gcLocation, value.x, value.y, value.z, value.w);
        }
    }

    /**
     * set a uniform value
     *
     * @param name uniform name
     * @param value uniform value
     */
    public void setUniform(String name, Matrix4f value) {
        int gcLocation = glGetUniformLocation(program, name); // location in the graphic card
        FloatBuffer buffer = BufferUtils.createFloatBuffer(16); // 4*4 colums*rows of data
        value.get(buffer);
        if (gcLocation != -1) {
            glUniformMatrix4fv(gcLocation, false, buffer);
        }
    }

    /** bind the shader */
    public void bind() {
        glUseProgram(program);
    }

    /**
     * format filename path
     *
     * @param filename name of the file
     * @return formatted filename path
     */
    private String readFile(String filename) {
        StringBuilder string = new StringBuilder();
        BufferedReader br;

        try {
            URL path = Thread.currentThread().getContextClassLoader().getResource("shaders/" + filename);
            br = new BufferedReader(new InputStreamReader(path.openStream()));
            String line;
            while ((line = br.readLine()) != null) {
                string.append(line);
                string.append("\n");
            }
            br.close();
        } catch (IOException | NullPointerException e) {
            // NullPointerException : fichier absent des ressources
            throw new IllegalStateException("Shader introuvable : shaders/" + filename, e);
        }
        return string.toString();
    }
}
