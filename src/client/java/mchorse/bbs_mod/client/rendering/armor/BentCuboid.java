package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.cubic.bend.BendStrips;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Set;

/** A cube of an armor bent with the limb that wears it. Its box, which the soft armor is sorted by, is the one of the bent quads. */
final class BentCuboid extends ModelPart.Cuboid
{
    private static final float NO_AREA = 1.0E-12F;

    private final ModelPart.Cuboid source;
    private final Matrix4f matrix;
    private final BendStrips strips;
    private final float[] quads;
    private final float[] normals;

    /** @param matrix where the cube is in the space of the armor */
    static BentCuboid create(ModelPart.Cuboid source, Matrix4f matrix, BendStrips strips)
    {
        ArmorGlintMesh.Recorder recorder = ArmorGlintMesh.record(source);
        float[][] bent = new float[recorder.quads.size()][];
        int count = 0;

        for (int i = 0; i < bent.length; i++)
        {
            bent[i] = strips.bend(transform(recorder.quads.get(i), matrix));
            count += bent[i].length;
        }

        float[] quads = new float[count];
        float[] normals = new float[count / BendStrips.QUAD * 3];
        int at = 0;

        for (int i = 0; i < bent.length; i++)
        {
            float[] rest = recorder.quads.get(i);
            /* The corners of a vanilla cube go around its normal the same way in every face, but not always to the same side */
            float side = Math.signum(cross(rest, 0).dot(recorder.normals.get(i)));

            for (int j = 0; j < bent[i].length; j += BendStrips.QUAD)
            {
                Vector3f normal = cross(bent[i], j).mul(side);
                int index = (at + j) / BendStrips.QUAD * 3;

                if (normal.lengthSquared() > NO_AREA)
                {
                    normal.normalize();
                }
                else
                {
                    normal.set(recorder.normals.get(i));
                }

                normals[index] = normal.x;
                normals[index + 1] = normal.y;
                normals[index + 2] = normal.z;
            }

            System.arraycopy(bent[i], 0, quads, at, bent[i].length);
            at += bent[i].length;
        }

        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (int i = 0; i < quads.length; i += BendStrips.VERTEX)
        {
            Vector3f point = new Vector3f(quads[i], quads[i + 1], quads[i + 2]).mul(16F);

            min.min(point);
            max.max(point);
        }

        return new BentCuboid(source, matrix, strips, quads, normals, min, max.sub(min));
    }

    private static Vector3f cross(float[] quads, int at)
    {
        int b = at + BendStrips.VERTEX;
        int c = b + BendStrips.VERTEX;
        int d = c + BendStrips.VERTEX;

        return new Vector3f(quads[c] - quads[at], quads[c + 1] - quads[at + 1], quads[c + 2] - quads[at + 2])
            .cross(quads[d] - quads[b], quads[d + 1] - quads[b + 1], quads[d + 2] - quads[b + 2]);
    }

    private static float[] transform(float[] vertices, Matrix4f matrix)
    {
        float[] moved = vertices.clone();
        Vector3f point = new Vector3f();

        for (int i = 0; i < moved.length; i += BendStrips.VERTEX)
        {
            matrix.transformPosition(moved[i], moved[i + 1], moved[i + 2], point);

            moved[i] = point.x;
            moved[i + 1] = point.y;
            moved[i + 2] = point.z;
        }

        return moved;
    }

    private BentCuboid(ModelPart.Cuboid source, Matrix4f matrix, BendStrips strips, float[] quads, float[] normals, Vector3f min, Vector3f size)
    {
        super(0, 0, min.x, min.y, min.z, size.x, size.y, size.z, 0F, 0F, 0F, false, 64F, 32F, Set.of());

        this.source = source;
        this.matrix = matrix;
        this.strips = strips;
        this.quads = quads;
        this.normals = normals;
    }

    /** The cube before the bend, which what is made from its texture is kept by. */
    ModelPart.Cuboid getSource()
    {
        return this.source;
    }

    /** Bends quads made on the source cube, in the layout of {@link BendStrips}. */
    float[] bend(float[] quads)
    {
        return this.strips.bend(transform(quads, this.matrix));
    }

    @Override
    public void renderCuboid(MatrixStack.Entry entry, VertexConsumer consumer, int light, int overlay, float red, float green, float blue, float alpha)
    {
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();

        for (int i = 0; i < this.quads.length; i += BendStrips.VERTEX)
        {
            int index = i / BendStrips.QUAD * 3;

            if (i % BendStrips.QUAD == 0)
            {
                entry.getNormalMatrix().transform(this.normals[index], this.normals[index + 1], this.normals[index + 2], normal);
            }

            entry.getPositionMatrix().transformPosition(this.quads[i], this.quads[i + 1], this.quads[i + 2], point);
            consumer.vertex(point.x, point.y, point.z, red, green, blue, alpha, this.quads[i + 3], this.quads[i + 4], overlay, light, normal.x, normal.y, normal.z);
        }
    }
}
