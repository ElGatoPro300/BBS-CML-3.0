package mchorse.bbs_mod.ui.film.effects;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL20;

/** The projection the depth of the scene was drawn with, which is what turns that depth into blocks. */
final class SceneProjection
{
    private final Matrix4f matrix = new Matrix4f();
    private boolean perspective;

    SceneProjection()
    {
        this.reset();
    }

    /** Keeps the projection of the scene, while it is still the one in use. */
    void capture()
    {
        Matrix4f projection = RenderSystem.getProjectionMatrix();

        this.perspective = projection.m23() < 0F && projection.m32() < 0F && projection.m11() > 0F;

        if (this.perspective)
        {
            this.matrix.set(projection);
        }
        else
        {
            this.reset();
        }
    }

    /** The one of the game with a render distance of 12 chunks. */
    private void reset()
    {
        this.matrix.setPerspective((float) Math.toRadians(70D), 16F / 9F, 0.05F, 768F);
    }

    /** Whether what was captured is the view of a camera, and not the usual one in place of something else. */
    boolean isPerspective()
    {
        return this.perspective;
    }

    Matrix4f get()
    {
        return this.matrix;
    }

    /** The two terms that turn the depth into blocks. */
    void uploadDepth(int location)
    {
        GL20.glUniform2f(location, this.matrix.m22(), this.matrix.m32());
    }
}
