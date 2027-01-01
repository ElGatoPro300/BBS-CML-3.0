package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.platform.VertexSink;
import mchorse.bbs_mod.platform.Vertices;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Replaces the UV of every vertex by the position of the vertex in the space of the form, projected on the plane its face looks
 * at. It is the Form mapping of the glint for the places where the own program of the glint cannot run (a shader pack draws the
 * glint with the program of its own, which only reads the UV): the layer of the pack reads these coordinates as if they were
 * the UV of the model, so the pattern is one mask over the whole form. Unlike the own program, which blends three projections,
 * each face takes the one of its dominant axis. Only for the glint layer, which has the format position and texture.
 */
public final class GlintFormUvConsumer extends VertexSink
{
    /** One block of the form is two units of the pattern, as in the own program of the glint. */
    private static final float UNITS_PER_BLOCK = 2F;

    private final VertexConsumer consumer;
    private final Matrix4f toForm;
    private final Matrix3f normalToForm;
    private final Vector3f position = new Vector3f();
    private final Vector3f local = new Vector3f();
    private final Vector3f normal = new Vector3f();

    /**
     * @param toForm       takes a position as the consumer receives it (with the stack of the form applied) back to the space of the form
     * @param normalToForm takes a normal as the consumer receives it back to the space of the form
     */
    public GlintFormUvConsumer(VertexConsumer consumer, Matrix4f toForm, Matrix3f normalToForm)
    {
        this.consumer = consumer;
        this.toForm = toForm;
        this.normalToForm = normalToForm;
    }

    @Override
    protected void onPosition(float x, float y, float z)
    {
        this.position.set(x, y, z);
    }

    @Override
    protected void onColor(int red, int green, int blue, int alpha)
    {}

    @Override
    protected void onTexture(float u, float v)
    {}

    @Override
    protected void onOverlay(int u, int v)
    {}

    @Override
    protected void onLight(int u, int v)
    {}

    /** The normal ends the vertex in the order the forms write it, so the vertex is written here, once its face is known. */
    @Override
    protected void onNormal(float x, float y, float z)
    {
        this.normal.set(x, y, z).mul(this.normalToForm);
        this.toForm.transformPosition(this.position, this.local);

        float ax = Math.abs(this.normal.x);
        float ay = Math.abs(this.normal.y);
        float az = Math.abs(this.normal.z);
        float u;
        float v;

        if (ax >= ay && ax >= az)
        {
            u = this.local.y;
            v = this.local.z;
        }
        else if (ay >= az)
        {
            u = this.local.x;
            v = this.local.z;
        }
        else
        {
            u = this.local.x;
            v = this.local.y;
        }

        Vertices.positionTexture(this.consumer, this.position.x, this.position.y, this.position.z, u * UNITS_PER_BLOCK, v * UNITS_PER_BLOCK);
    }
}
