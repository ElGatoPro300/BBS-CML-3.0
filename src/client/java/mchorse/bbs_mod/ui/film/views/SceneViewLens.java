package mchorse.bbs_mod.ui.film.views;

import org.joml.Matrix4f;

/** The matrices of the camera of the game, for a view that has to match its picture. */
record SceneViewLens(Matrix4f view, Matrix4f projection)
{
    SceneViewLens(Matrix4f view, Matrix4f projection)
    {
        this.view = new Matrix4f(view);
        this.projection = new Matrix4f(projection);
    }
}
