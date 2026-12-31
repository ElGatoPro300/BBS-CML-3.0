package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import org.joml.Matrix4f;
import org.joml.Vector2f;

/** The projection the depth of the scene was drawn with, which is what turns that depth into blocks. */
final class SceneProjection
{
    private final Matrix4f matrix = new Matrix4f();
    private boolean perspective;
    private boolean known;

    /** Keeps the projection of the scene, while it is still the one in use. */
    void capture()
    {
        Matrix4f projection = BBSRendering.getProjectionMatrix();

        this.perspective = projection.m23() < 0F && projection.m32() > 0F && projection.m11() > 0F;

        if (this.perspective)
        {
            this.matrix.set(projection);
            this.known = true;
        }
        else
        {
            this.reset();
        }
    }

    /** The one of the game with a render distance of 12 chunks. */
    private void reset()
    {
        DepthConvention.perspective(this.matrix, (float) Math.toRadians(70D), 16F / 9F, 0.05F, 768F);
        this.known = true;
    }

    /** Whether what was captured is the view of a camera, and not the usual one in place of something else. */
    boolean isPerspective()
    {
        return this.perspective;
    }

    Matrix4f get()
    {
        /* It depends on the device, which is not there yet when this is made */
        if (!this.known)
        {
            this.reset();
        }

        return this.matrix;
    }

    /** The two terms that turn the depth into blocks. */
    void setDepth(UniformBlock block)
    {
        Vector2f terms = DepthConvention.distanceTerms(this.get());

        block.set("u_projection", terms.x, terms.y);
    }
}
