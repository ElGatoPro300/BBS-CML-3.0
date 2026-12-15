package mchorse.bbs_mod.forms.renderers.mob;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.List;

/** Keeps the quads a model writes: the position and the texture coordinates of each corner. */
public final class MobFaceRecorder implements VertexConsumer
{
    /** Five numbers per corner: x, y, z, u, v. */
    public static final int CORNER = 5;

    /* Set while the faces of a mob at rest are taken: the bone the cuboid being written belongs to */
    private static boolean tagging;
    private static String cuboidBone = "";

    private final List<float[]> quads = new ArrayList<>();
    private final List<String> bones = new ArrayList<>();
    private float[] quad = new float[CORNER * 4];
    private String quadBone = "";
    private int corners;

    /** Makes the recorders keep the bone each quad belongs to, as the cuboids report them, until it is turned off. */
    public static void tagging(boolean on)
    {
        tagging = on;
        cuboidBone = "";
    }

    public static boolean isTagging()
    {
        return tagging;
    }

    /** Called by a model part where a cuboid starts ({@code bone}) and ends ({@code null}). */
    public static void cuboid(String bone)
    {
        cuboidBone = bone == null ? "" : bone;
    }

    /** @return the bone of each quad of {@link #quads}, empty for the ones of no bone */
    public List<String> bones()
    {
        this.close();

        return this.bones;
    }

    /** @return the whole quads written so far, four corners each */
    public List<float[]> quads()
    {
        this.close();

        return this.quads;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        if (this.corners == 4)
        {
            this.close();
        }

        int at = this.corners * CORNER;

        if (this.corners == 0)
        {
            this.quadBone = cuboidBone;
        }

        this.quad[at] = x;
        this.quad[at + 1] = y;
        this.quad[at + 2] = z;
        this.corners += 1;

        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        if (this.corners > 0)
        {
            int at = (this.corners - 1) * CORNER;

            this.quad[at + 3] = u;
            this.quad[at + 4] = v;
        }

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    private void close()
    {
        if (this.corners == 4)
        {
            this.quads.add(this.quad);
            this.bones.add(this.quadBone);
            this.quad = new float[CORNER * 4];
            this.corners = 0;
        }
    }
}
