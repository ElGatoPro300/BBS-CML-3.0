package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelData;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class CubicCubeRenderer implements ICubicRenderer
{
    private final static Vector3f v1 = new Vector3f();
    private final static Vector3f v2 = new Vector3f();
    private final static Vector3f v3 = new Vector3f();

    private final static Vector3f n1 = new Vector3f();
    private final static Vector3f n2 = new Vector3f();
    private final static Vector3f n3 = new Vector3f();

    private final static Vector2f u1 = new Vector2f();
    private final static Vector2f u2 = new Vector2f();
    private final static Vector2f u3 = new Vector2f();

    private static Matrix4f modelM = new Matrix4f();
    private static Matrix3f normalM = new Matrix3f();

    protected float r = 1F;
    protected float g = 1F;
    protected float b = 1F;
    protected float a = 1F;
    protected int light;
    protected int overlay;
    protected StencilMap stencilMap;

    /* Temporary variables to avoid allocating and GC vectors */
    protected Vector3f normal = new Vector3f();
    protected Vector4f vertex = new Vector4f();

    private ModelVertex modelVertex = new ModelVertex();
    private ShapeKeys shapeKeys;
    private LimbMeshes meshes;
    /** Whether the program leaves out the holes of a limb, and the ones of the last limb that was written, or {@code null}. */
    private boolean holed;
    private Holes holes;
    private int[] spots;
    private int corner;

    public static void moveToPivot(MatrixStack stack, Vector3f pivot)
    {
        stack.translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F);
    }

    public static void rotate(MatrixStack stack, Vector3f rotation)
    {
        if (rotation.x == 0 && rotation.y == 0 && rotation.z == 0)
        {
            return;
        }

        Matrix4f matrix4f = new Matrix4f();
        Matrix3f matrix3f = new Matrix3f();

        modelM.identity();
        matrix4f.identity().rotateZ(MathUtils.toRad(rotation.z));
        modelM.mul(matrix4f);

        matrix4f.identity().rotateY(MathUtils.toRad(rotation.y));
        modelM.mul(matrix4f);

        matrix4f.identity().rotateX(MathUtils.toRad(rotation.x));
        modelM.mul(matrix4f);

        normalM.identity();
        matrix3f.identity().rotateZ(MathUtils.toRad(rotation.z));
        normalM.mul(matrix3f);

        matrix3f.identity().rotateY(MathUtils.toRad(rotation.y));
        normalM.mul(matrix3f);

        matrix3f.identity().rotateX(MathUtils.toRad(rotation.x));
        normalM.mul(matrix3f);

        stack.peek().getPositionMatrix().mul(modelM);
        stack.peek().getNormalMatrix().mul(normalM);
    }

    public static void moveBackFromPivot(MatrixStack stack, Vector3f pivot)
    {
        stack.translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
    }

    public CubicCubeRenderer(int light, int overlay, StencilMap stencilMap, ShapeKeys shapeKeys)
    {
        this.light = light;
        this.overlay = overlay;
        this.stencilMap = stencilMap;
        this.shapeKeys = shapeKeys;
    }

    public void setColor(float r, float g, float b, float a)
    {
        this.r = r;
        this.g = g;
        this.b = b;
        this.a = a;
    }

    /**
     * Lets the limbs change: the shapes come from the ones the model keeps.
     *
     * @param program the one they are going to be drawn with
     */
    public CubicCubeRenderer withMeshes(LimbMeshes meshes, ShaderProgram program)
    {
        this.meshes = meshes;
        this.holed = Holes.areSupportedBy(program);

        return this;
    }

    @Override
    public boolean takesShape()
    {
        return true;
    }

    @Override
    public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model model)
    {
        LimbMesh limb = this.meshes == null ? null : this.meshes.get(group, this.shapeKeys);

        this.holes = limb == null || !this.holed ? null : limb.getHoles();
        this.spots = this.holes == null ? null : limb.getSpots();

        if (limb != null)
        {
            this.renderLimb(builder, stack, group, limb);

            return false;
        }

        for (ModelCube cube : group.cubes)
        {
            this.renderCube(builder, stack, group, cube);
        }

        for (ModelMesh mesh : group.meshes)
        {
            this.renderMesh(builder, stack, model, group, mesh);
        }

        return false;
    }

    /**
     * Draws what was written of a group.
     *
     * @param draw draws the buffer
     */
    void drawHoled(ShaderProgram program, Runnable draw)
    {
        if (this.holes == null)
        {
            draw.run();

            return;
        }

        this.holes.begin(program, this.overlay);

        try
        {
            draw.run();
        }
        finally
        {
            this.holes.finish();
        }
    }

    protected void renderCube(BufferBuilder builder, MatrixStack stack, ModelGroup group, ModelCube cube)
    {
        stack.push();
        moveToPivot(stack, cube.pivot);
        rotate(stack, cube.rotate);
        moveBackFromPivot(stack, cube.pivot);

        for (ModelQuad quad : cube.quads)
        {
            this.normal.set(quad.normal.x, quad.normal.y, quad.normal.z);
            this.turnNormal(stack, group);

            if (quad.vertices.size() == 4)
            {
                this.writeVertex(builder, stack, group, quad.vertices.get(0), this.normal);
                this.writeVertex(builder, stack, group, quad.vertices.get(1), this.normal);
                this.writeVertex(builder, stack, group, quad.vertices.get(2), this.normal);
                this.writeVertex(builder, stack, group, quad.vertices.get(0), this.normal);
                this.writeVertex(builder, stack, group, quad.vertices.get(2), this.normal);
                this.writeVertex(builder, stack, group, quad.vertices.get(3), this.normal);
            }
        }

        stack.pop();
    }

    protected void renderMesh(BufferBuilder builder, MatrixStack stack, Model model, ModelGroup group, ModelMesh mesh)
    {
        stack.push();
        moveToPivot(stack, mesh.origin);
        rotate(stack, mesh.rotate);
        moveBackFromPivot(stack, mesh.origin);

        ModelData baseData = mesh.baseData;

        for (int i = 0, c = baseData.vertices.size() / 3; i < c; i++)
        {
            mesh.readVertex(i * 3, this.shapeKeys, v1, n1, u1);
            mesh.readVertex(i * 3 + 1, this.shapeKeys, v2, n2, u2);
            mesh.readVertex(i * 3 + 2, this.shapeKeys, v3, n3, u3);

            /* Write vertices */
            this.normal.set(n1.x, n1.y, n1.z);
            this.turnNormal(stack, group);
            this.modelVertex.set(v1, u1, model);
            this.writeVertex(builder, stack, group, this.modelVertex, this.normal);

            this.normal.set(n2.x, n2.y, n2.z);
            this.turnNormal(stack, group);
            this.modelVertex.set(v2, u2, model);
            this.writeVertex(builder, stack, group, this.modelVertex, this.normal);

            this.normal.set(n3.x, n3.y, n3.z);
            this.turnNormal(stack, group);
            this.modelVertex.set(v3, u3, model);
            this.writeVertex(builder, stack, group, this.modelVertex, this.normal);
        }

        stack.pop();
    }

    /** Draws a limb as it is now, in place of its cubes and meshes. */
    private void renderLimb(BufferBuilder builder, MatrixStack stack, ModelGroup group, LimbMesh limb)
    {
        float[] positions = limb.getPositions();
        float[] normals = limb.getNormals();
        float[] uvs = limb.getUvs();

        for (int i = 0, c = limb.getVertexCount(); i < c; i++)
        {
            this.corner = i;
            this.modelVertex.vertex.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]);
            this.modelVertex.uv.set(uvs[i * 2], uvs[i * 2 + 1]);
            this.normal.set(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]);
            this.turnNormal(stack, group);
            this.writeVertex(builder, stack, group, this.modelVertex, this.normal);
        }
    }

    private void turnNormal(MatrixStack stack, ModelGroup group)
    {
        stack.peek().getNormalMatrix().transform(this.normal);

        /* A stretched limb does not keep their length, and the buffer has no room for more than 1 */
        if (group.shape != null && this.normal.lengthSquared() > 0F)
        {
            this.normal.normalize();
        }
    }

    protected void writeVertex(BufferBuilder builder, MatrixStack stack, ModelGroup group, ModelVertex vertex, Vector3f normal)
    {
        this.vertex.set(vertex.vertex.x, vertex.vertex.y, vertex.vertex.z, 1);
        stack.peek().getPositionMatrix().transform(this.vertex);

        builder.vertex(this.vertex.x, this.vertex.y, this.vertex.z)
            .color(this.r * group.color.r, this.g * group.color.g, this.b * group.color.b, this.a * group.color.a)
            .texture(vertex.uv.x, vertex.uv.y)
            .overlay(this.spots == null ? this.overlay : this.spots[this.corner]);

        if (this.stencilMap != null)
        {
            builder.light(stencilMap.increment ? group.index : 0, 0);
        }
        else
        {
            int u = (int) Lerps.lerp(this.light & '\uffff', LightmapTextureManager.MAX_BLOCK_LIGHT_COORDINATE, MathUtils.clamp(group.lighting, 0F, 1F));
            int v = this.light >> 16 & '\uffff';

            builder.light(u, v);
        }

        builder.normal(normal.x, normal.y, normal.z).next();
    }
}
