package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Outline (Geometry) of a mob. A mob is drawn by the vanilla renderer, so there is no model of cubes to build a shell of
 * once: while the mob of a form is drawn, the cuboids that its parts draw are collected with the matrix they are drawn with, and
 * when the form is done the shell of each one is drawn, from the outermost layer to the innermost, in the space of the draw. The
 * armor and anything else vanilla draws with a model part is collected too, so it is outlined with the mob. The shell is made
 * again every frame (a mob has a few cuboids), there is nothing to cache.
 *
 * <p>Limits: only the layers of the Form scope are drawn (the Limb scope is not looked at), the gradient and the Rainbow are measured over the box of
 * the collected cuboids in the space of the form, the filters and the sides of the Faces mode are not applied or are those of the local
 * space of each cuboid, and a mob that is drawn later (translucent, no shading) is not outlined. Render thread only.</p>
 */
public final class OutlineMobShells
{
    /** How many cells a side of a face is cut into when a gradient is given to the vertices. */
    private static final int GRADIENT_DIVISIONS = 8;
    /** The scope that is collecting now, or {@code null}. */
    private static Scope active;

    private OutlineMobShells()
    {}

    /**
     * Begins collecting the cuboids drawn for a form until the scope is closed, when their shells are drawn.
     *
     * @param opacity the opacity the form is drawn with, which the alpha of every style is multiplied by
     * @param stack   the stack the form is drawn with, before the renderer of the mob moves it: its matrix takes the space of the form to the one of the draw, and
     *                the gradient and the Rainbow are measured in the space of the form
     */
    public static Scope begin(Form form, boolean picking, float opacity, MatrixStack stack)
    {
        Scope previous = active;

        /* While a scope is inert (picking, the shadow map) nothing is collected, not even for the one around it */
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, picking);

        Matrix4f toForm = new Matrix4f(stack.peek().getPositionMatrix()).invert();

        active = layers.isEmpty() ? null : new Scope(previous, layers, opacity, toForm);

        return layers.isEmpty() ? new Scope(previous, layers, opacity, toForm) : active;
    }

    /** Called when a part of a mob draws one of its cuboids: keeps it, once, for the form that is being drawn. */
    public static void collect(ModelPart.Cuboid cuboid, MatrixStack.Entry entry)
    {
        if (active != null)
        {
            active.add(cuboid, entry.getPositionMatrix());
        }
    }

    public static final class Scope implements AutoCloseable
    {
        private final Scope previous;
        private final List<OutlineGeometryLayer> layers;
        private final float opacity;
        private final List<Collected> cuboids = new ArrayList<>();
        /** A cuboid can be drawn more than once for the same form (the silhouette of a queued draw, a group of bones): it counts once. */
        private final Map<ModelPart.Cuboid, Boolean> seen = new IdentityHashMap<>();

        /** The way from the space of the draw back to the space of the form. */
        private final Matrix4f toForm;
        /** The box of every corner of every cuboid in the space of the form, or {@code null} until it is needed. */
        private float[] formBox;

        private Scope(Scope previous, List<OutlineGeometryLayer> layers, float opacity, Matrix4f toForm)
        {
            this.previous = previous;
            this.layers = layers;
            this.opacity = opacity;
            this.toForm = toForm;
        }

        private void add(ModelPart.Cuboid cuboid, Matrix4f matrix)
        {
            if (this.seen.put(cuboid, Boolean.TRUE) == null)
            {
                this.cuboids.add(new Collected(new Matrix4f(matrix), cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ));
            }
        }

        @Override
        public void close()
        {
            active = this.previous;

            if (!this.cuboids.isEmpty() && !this.layers.isEmpty())
            {
                this.draw();
            }
        }

        /* After the body, in one pass: the color and the depth of the rim together, where the body is not in front of it */
        private void draw()
        {
            /* The gradient and the Rainbow are measured over the box of all the cuboids, in the space of the form */
            OutlineImmediateLayers.Space space = new OutlineImmediateLayers.Space()
            {
                @Override
                public Matrix4f toForm()
                {
                    return Scope.this.toForm;
                }

                @Override
                public ColorBounds bounds(float grow)
                {
                    return Scope.this.bounds(grow);
                }
            };

            OutlineImmediateLayers.run(this.layers, this.opacity, true, space, this::drawLayer);
        }

        /** @return the box of the cuboids in the space of the form, grown by the width of the layer */
        private ColorBounds bounds(float grow)
        {
            if (this.formBox == null)
            {
                this.formBox = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

                Vector3f corner = new Vector3f();

                for (Collected cuboid : this.cuboids)
                {
                    for (int i = 0; i < 8; i++)
                    {
                        corner.set((i & 1) == 0 ? cuboid.minX / 16F : cuboid.maxX / 16F, (i & 2) == 0 ? cuboid.minY / 16F : cuboid.maxY / 16F, (i & 4) == 0 ? cuboid.minZ / 16F : cuboid.maxZ / 16F);
                        cuboid.matrix.transformPosition(corner);
                        this.toForm.transformPosition(corner);

                        this.formBox[0] = Math.min(this.formBox[0], corner.x);
                        this.formBox[1] = Math.min(this.formBox[1], corner.y);
                        this.formBox[2] = Math.min(this.formBox[2], corner.z);
                        this.formBox[3] = Math.max(this.formBox[3], corner.x);
                        this.formBox[4] = Math.max(this.formBox[4], corner.y);
                        this.formBox[5] = Math.max(this.formBox[5], corner.z);
                    }
                }
            }

            return new ColorBounds(this.formBox[0] - grow, this.formBox[1] - grow, this.formBox[2] - grow, this.formBox[3] + grow, this.formBox[4] + grow, this.formBox[5] + grow);
        }

        private void drawLayer(ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer)
        {
            /* Under a pack the program reads only the color of the vertices, so a gradient is given to them: the faces are cut into cells that carry it */
            boolean pack = BBSRendering.useIrisWorldEntityShader(true);
            OutlineGradient spread = pack ? layer.style().asGradient(OutlineGeometryPaint.clock(layer.style())) : null;
            boolean gradient = spread != null && spread.isVisible();
            int cut = gradient ? GRADIENT_DIVISIONS : 1;
            int perCuboid = OutlineShellBuilder.NORMALS.length * cut * cut * OutlineShellBuilder.TRIANGLES.length;
            float[] drawn = new float[this.cuboids.size() * perCuboid * 3];
            float[] inForm = gradient ? new float[drawn.length] : null;
            int[] faceOf = new int[this.cuboids.size() * perCuboid];
            int at = 0;
            Vector3f position = new Vector3f();

            for (Collected cuboid : this.cuboids)
            {
                float[][] bounds = {
                    {cuboid.minX / 16F - grow, cuboid.minY / 16F - grow, cuboid.minZ / 16F - grow},
                    {cuboid.maxX / 16F + grow, cuboid.maxY / 16F + grow, cuboid.maxZ / 16F + grow}
                };

                /* A mirrored matrix turns the winding the other way: the shell turns with it */
                boolean mirrored = cuboid.matrix.determinant() < 0F;

                for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
                {
                    float[][] corners = new float[4][];

                    for (int k = 0; k < 4; k++)
                    {
                        int[] pick = OutlineShellBuilder.CORNERS[face][k];

                        corners[k] = new float[] {bounds[pick[0]][0], bounds[pick[1]][1], bounds[pick[2]][2]};
                    }

                    for (int i = 0; i < cut; i++)
                    {
                        for (int j = 0; j < cut; j++)
                        {
                            for (int t = 0; t < OutlineShellBuilder.TRIANGLES.length; t++)
                            {
                                int corner = OutlineShellBuilder.TRIANGLES[mirrored ? OutlineShellBuilder.TRIANGLES.length - 1 - t : t];
                                float s = (corner == 1 || corner == 2 ? i + 1 : i) / (float) cut;
                                float v = (corner >= 2 ? j + 1 : j) / (float) cut;

                                for (int axis = 0; axis < 3; axis++)
                                {
                                    position.setComponent(axis, corners[0][axis] * (1F - s) * (1F - v) + corners[1][axis] * s * (1F - v) + corners[2][axis] * s * v + corners[3][axis] * (1F - s) * v);
                                }

                                cuboid.matrix.transformPosition(position);
                                faceOf[at] = face;
                                drawn[at * 3] = position.x;
                                drawn[at * 3 + 1] = position.y;
                                drawn[at * 3 + 2] = position.z;

                                if (gradient)
                                {
                                    this.toForm.transformPosition(position);
                                    inForm[at * 3] = position.x;
                                    inForm[at * 3 + 1] = position.y;
                                    inForm[at * 3 + 2] = position.z;
                                }

                                at += 1;
                            }
                        }
                    }
                }
            }

            byte[] colors = null;

            if (gradient)
            {
                /* The positions are in the space of the form already, so the row of the gradient is taken with no matrix between */
                Vector4f row = OutlineGradientPaint.row(spread, this.bounds(grow), new Matrix4f());

                colors = OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(spread, row, this.opacity, 1F, 1F, 1F, false, true), inForm);
            }

            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

            for (int i = 0; i < at; i++)
            {
                builder.vertex(drawn[i * 3], drawn[i * 3 + 1], drawn[i * 3 + 2])
                    .color(colors == null ? channel(color[0]) : colors[i * 4] & 255, colors == null ? channel(color[1]) : colors[i * 4 + 1] & 255,
                        colors == null ? channel(color[2]) : colors[i * 4 + 2] & 255, colors == null ? channel(color[3]) : colors[i * 4 + 3] & 255)
                    .texture(2F * faceOf[i], 0F)
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal(0F, 1F, 0F);
            }

            BuiltBuffer built = builder.endNullable();

            if (built != null)
            {
                RenderSystem.setShader(() -> program);
                BufferRenderer.drawWithGlobalProgram(built);
            }
        }

        private static int channel(float value)
        {
            return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
        }
    }

    /** A cuboid with the matrix of the part that drew it, and its bounds in the units of the model (sixteenths of a block). */
    private record Collected(Matrix4f matrix, float minX, float minY, float minZ, float maxX, float maxY, float maxZ)
    {}
}
