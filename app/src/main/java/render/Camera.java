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

import org.joml.Matrix4f;
import org.joml.Vector3f;

public class Camera {
    private Vector3f position;
    private Matrix4f projection;

    /**
     * create a camera
     *
     * @param width
     * @param height
     */
    public Camera(int width, int height) {
        this.position = new Vector3f(0, 0, 0);
        setProjection(width, height);
    }

    /**
     * set the projection of the camera
     *
     * @param width
     * @param height
     */
    public void setProjection(int width, int height) {
        this.projection = new Matrix4f().setOrtho2D(-width / 2, width / 2, -height / 2, height / 2);
    }

    /**
     * set the position of the camera with a vector position
     *
     * @param position vector position
     */
    public void setPosition(Vector3f position) {
        this.position = position;
    }

    /**
     * set the position of the camera with a x, y, z position
     *
     * @param position x, y, z position
     */
    public void addPosition(Vector3f position) {
        this.position.add(position);
    }

    /**
     * get the current camera position
     *
     * @return current camera position as a vector
     */
    public Vector3f getPosition() {
        return this.position;
    }

    /**
     * get the current camera projection
     *
     * @return current camera projection as a matrix
     */
    public Matrix4f getUntransformedProjection() {
        return projection;
    }

    /**
     * get the current camera projection translated by the camera position
     *
     * @return current camera projection as a matrix
     */
    public Matrix4f getProjection() {
        return getProjection(new Matrix4f());
    }

    /**
     * Comme {@link #getProjection()}, écrite dans {@code dest} : évite de créer une matrice à chaque
     * appel dans les boucles de rendu.
     */
    public Matrix4f getProjection(Matrix4f dest) {
        // arrondie au pixel : la caméra glisse en continu, mais les traits fins du sol (moins d'un
        // pixel) scintilleraient s'ils tombaient entre deux pixels d'une image à l'autre
        return projection.translate(Math.round(position.x), Math.round(position.y), 0, dest);
    }
}
