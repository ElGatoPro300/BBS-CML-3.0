package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.mixin.client.ModelPartCuboidAccessor;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Outline (Geometry) of a mob. A mob is drawn by the vanilla renderer, so there is no model of cubes to build a shell of
 * once: while the mob of a form is drawn, the cuboids that its parts draw are collected with the matrix they are drawn with, and
 * when the form is done the shell of each one is drawn, from the outermost layer to the innermost, in the space of the draw. The
 * armor and anything else vanilla draws with a model part is collected too, so it is outlined with the mob. The shell is made
 * again every frame (a mob has a few cuboids), there is nothing to cache.
 *
 * <p>The box of a cuboid is read from the vertices of its quads (they include the dilation of the armor and the layers, which the fields {@code minX..maxZ} of the cuboid do not), and so is
 * the UV of each face: the shell shows, on the side that is seen, the UV of the opposite face of the cuboid corner by corner, with the texture the layer that drew the cuboid was
 * bound to. The texture gives the transparency (the outline follows the opaque texels) and the modes of the paint. The gradient and the Rainbow are measured over the box of the
 * collected cuboids in the space of the form.</p>
 *
 * <p>The filters are applied over the collected cuboids: the minimum block size and omit inner faces. The sides of the Faces mode are those of the space of the form, by where the
 * normal of the face points (top is up), because the axes of a vanilla cuboid are flipped and turn with every bone.</p>
 *
 * <p>Limits: only the layers of the Form scope are drawn (the Limb scope is not looked at), under a shader pack the program reads one texture so the Replace mode does not follow the transparency and Add, Screen and Mix are the Multiply one,
 * and a mob that is drawn later (translucent, no shading) is not outlined. Render thread only.</p>
 */
public final class OutlineMobShells
{
        private static final float EPSILON = 1.0E-5F;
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

    /**
     * Called when a part of a mob draws one of its cuboids: keeps it, once, for the form that is being drawn.
     *
     * @param layer the layer the cuboid is drawn into, which tells the texture it is drawn with
     */
    public static void collect(ModelPart.Cuboid cuboid, MatrixStack.Entry entry, RenderLayer layer)
    {
        if (active != null)
        {
            active.add(cuboid, entry.getPositionMatrix(), layer);
        }
    }

    /** Called when a layer of the game starts to draw: keeps the texture it is bound to, for the cuboids that were put in it. */
    public static void noteTexture(RenderLayer layer, int texture)
    {
        if (active != null)
        {
            active.textures.put(layer, texture);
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
        /** The texture each layer of the game was bound to when it drew. */
        private final Map<RenderLayer, Integer> textures = new IdentityHashMap<>();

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

        private void add(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer)
        {
            if (this.seen.put(cuboid, Boolean.TRUE) == null)
            {
                this.cuboids.add(Collected.of(cuboid, new Matrix4f(matrix), layer));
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
                        corner.set((i & 1) == 0 ? cuboid.box[0] / 16F : cuboid.box[3] / 16F, (i & 2) == 0 ? cuboid.box[1] / 16F : cuboid.box[4] / 16F, (i & 4) == 0 ? cuboid.box[2] / 16F : cuboid.box[5] / 16F);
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

        /** @return the image the outline of a style reads for a group of cuboids: the one it names, or the texture the layer of the group was drawn with; 0 when there is none */
        private static int imageOf(OutlineGeometryStyle style, int groupTexture)
        {
            if (style.texture() != null)
            {
                Texture named = BBSModClient.getTextures().getTexture(style.texture());

                return named == null ? 0 : named.id;
            }

            return groupTexture;
        }

        private void drawLayer(ShaderProgram program, float grow, float[] color, OutlineGeometryLayer layer)
        {
            /* The cuboids are drawn by groups, one for each texture their layers were bound to */
            Map<Integer, List<Collected>> groups = new LinkedHashMap<>();

            for (Collected cuboid : this.cuboids)
            {
                groups.computeIfAbsent(this.textures.getOrDefault(cuboid.layer, 0), (key) -> new ArrayList<>()).add(cuboid);
            }

            boolean pack = BBSRendering.useIrisWorldEntityShader(true);
            int white = RenderSystem.getShaderTexture(0);
            Map<Collected, boolean[]> keep = this.filtered(layer.style(), grow);

            try
            {
                for (Map.Entry<Integer, List<Collected>> group : groups.entrySet())
                {
                    this.drawGroup(program, pack, grow, color, layer, group.getValue(), imageOf(layer.style(), group.getKey()), white, keep);
                }
            }
            finally
            {
                RenderSystem.setShaderTexture(0, white);

                if (!pack)
                {
                    OutlineGeometryPaint.noTexture(program);
                }
            }
        }

        private void drawGroup(ShaderProgram program, boolean pack, float grow, float[] color, OutlineGeometryLayer layer, List<Collected> cuboids, int image, int white, Map<Collected, boolean[]> keep)
        {
            OutlineGeometryStyle style = layer.style();
            boolean textured = image > 0 && style.textureMode() != OutlineTextureMode.REPLACE;

            /* The texture: the own program combines it by the mode and follows its transparency; the program of a pack multiplies it by the color of the vertices */
            if (!pack)
            {
                OutlineGeometryPaint.texture(program, style, image > 0, false);
                RenderSystem.setShaderTexture(0, image > 0 ? image : white);
            }
            else if (textured)
            {
                RenderSystem.setShaderTexture(0, image);

                color = OutlineGeometryPaint.flat(style, this.opacity, true);

                if (color == null)
                {
                    return;
                }
            }

            /* The Faces mode through the program of a pack: the color of each side is on the vertices */
            float[] sideColors = pack && style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, this.opacity, textured) : null;

            if (pack && style.mode() == OutlineGeometryColorMode.FACES && sideColors == null)
            {
                return;
            }

            /* Under a pack the program reads only the color of the vertices, so a gradient is given to them: the faces are cut into cells that carry it */
            OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
            OutlineTextureMode mode = style.textureMode();
            /* The image alone (the Texture mode) shows no color, so no gradient */
            boolean gradient = spread != null && spread.isVisible() && !(textured && mode == OutlineTextureMode.TEXTURE);
            /* The program of a pack reads one texture. With an image and a mode that combines it with the color, the image is drawn in one draw and the color over it in
             * another with the blending of the mode (Multiply by the gradient, Add, Screen and Mix); the program cannot do it in one */
            boolean twoPass = pack && textured && (mode == OutlineTextureMode.ADD || mode == OutlineTextureMode.SCREEN || mode == OutlineTextureMode.MIX || (mode == OutlineTextureMode.MULTIPLY && gradient));
            /* The gradient is the texture: the coordinate along it is linear in the position, so the UV of the corners interpolate it exactly and a face needs no cells */
            boolean byTexture = gradient;
            int cut = 1;
            int perCuboid = OutlineShellBuilder.NORMALS.length * cut * cut * OutlineShellBuilder.TRIANGLES.length;
            float[] drawn = new float[cuboids.size() * perCuboid * 3];
            float[] uvs = new float[cuboids.size() * perCuboid * 2];
            float[] inForm = gradient ? new float[drawn.length] : null;
            int[] faceOf = new int[cuboids.size() * perCuboid];
            int at = 0;
            Vector3f normal = new Vector3f();
            Vector3f position = new Vector3f();

            for (Collected cuboid : cuboids)
            {
                float[][] bounds = {
                    {cuboid.box[0] / 16F - grow, cuboid.box[1] / 16F - grow, cuboid.box[2] / 16F - grow},
                    {cuboid.box[3] / 16F + grow, cuboid.box[4] / 16F + grow, cuboid.box[5] / 16F + grow}
                };

                /* A mirrored matrix turns the winding the other way: the shell turns with it */
                boolean mirrored = cuboid.matrix.determinant() < 0F;

                boolean[] kept = keep.get(cuboid);

                for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
                {
                    if (kept != null && !kept[face])
                    {
                        continue;
                    }

                    int side = this.sideOf(cuboid, face, normal);
                    float[][] corners = new float[4][5];

                    for (int k = 0; k < 4; k++)
                    {
                        int[] pick = OutlineShellBuilder.CORNERS[face][k];

                        corners[k][0] = bounds[pick[0]][0];
                        corners[k][1] = bounds[pick[1]][1];
                        corners[k][2] = bounds[pick[2]][2];

                        if (cuboid.uv != null)
                        {
                            corners[k][3] = cuboid.uv[face][k][0];
                            corners[k][4] = cuboid.uv[face][k][1];
                        }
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
                                    position.setComponent(axis, bilerp(corners, axis, s, v));
                                }

                                uvs[at * 2] = bilerp(corners, 3, s, v);
                                uvs[at * 2 + 1] = bilerp(corners, 4, s, v);

                                cuboid.matrix.transformPosition(position);
                                faceOf[at] = side;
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
            float[] gradientUv = null;

            if (sideColors != null)
            {
                colors = new byte[at * 4];

                for (int i = 0; i < at; i++)
                {
                    for (int channel = 0; channel < 4; channel++)
                    {
                        colors[i * 4 + channel] = (byte) channel(sideColors[faceOf[i] * 4 + channel]);
                    }
                }
            }
            else if (gradient)
            {
                /* The positions are in the space of the form already, so the row of the gradient is taken with no matrix between */
                Vector4f row = OutlineGradientPaint.row(spread, this.bounds(grow), new Matrix4f());
                OutlineGradientPaint.Vertices paint = new OutlineGradientPaint.Vertices(spread, row, this.opacity, 1F, 1F, 1F, false, true);

                gradientUv = OutlineGradientPaint.vertexUv(paint, inForm);
            }

            if (twoPass)
            {
                this.drawTwoPass(program, style, image, white, drawn, uvs, gradientUv, spread, faceOf, at, colors, color);

                return;
            }

            if (gradientUv != null)
            {
                /* No image to show: the gradient is the image */
                System.arraycopy(gradientUv, 0, uvs, 0, at * 2);
                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));

                color = new float[] {1F, 1F, 1F, this.opacity};
            }

            submit(program, pack, drawn, uvs, faceOf, at, colors, color);
        }

        /**
         * The two draws of a textured layer through the program of a pack, over the same geometry (as the model form does): Multiply is the image, then the gradient
         * multiplying it; Add, Screen and Mix are the color (the gradient, the sides or the solid color), then the image with the blending of the mode. The second draw
         * writes no depth and tests with the first draw's (the same program and the same vertices give the same depth), and the light is the maximum for it.
         */
        private void drawTwoPass(ShaderProgram program, OutlineGeometryStyle style, int image, int white, float[] drawn, float[] imageUv, float[] gradientUv, OutlineGradient spread, int[] faceOf, int at, byte[] sides, float[] solid)
        {
            OutlineTextureMode mode = style.textureMode();
            float[] plain = {1F, 1F, 1F, this.opacity};
            int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
            float[] blendColor = new float[4];
            boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

            GL11.glGetFloatv(0x8005, blendColor);

            try
            {
                if (mode == OutlineTextureMode.MULTIPLY)
                {
                    RenderSystem.setShaderTexture(0, image);
                    submit(program, true, drawn, imageUv, faceOf, at, null, plain);

                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                    RenderSystem.depthMask(false);
                    RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
                    submit(program, true, drawn, gradientUv, faceOf, at, null, plain);

                    return;
                }

                /* The color without the texture */
                if (gradientUv != null)
                {
                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                    submit(program, true, drawn, gradientUv, faceOf, at, null, plain);
                }
                else
                {
                    RenderSystem.setShaderTexture(0, white);
                    submit(program, true, drawn, imageUv, faceOf, at, sides, solid);
                }

                /* The texture over it, with the blending of the mode */
                RenderSystem.depthMask(false);

                if (mode == OutlineTextureMode.ADD)
                {
                    RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                }
                else if (mode == OutlineTextureMode.SCREEN)
                {
                    RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE);
                }
                else
                {
                    GL14.glBlendColor(0F, 0F, 0F, style.textureMix());
                    RenderSystem.blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                }

                RenderSystem.setShaderTexture(0, image);
                submit(program, true, drawn, imageUv, faceOf, at, null, plain);
            }
            finally
            {
                RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
                GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3]);
                RenderSystem.depthMask(mask);
            }
        }

        /** Draws the triangles: the positions as drawn, their UV, the color of every vertex (or the one color), at the maximum light. */
        private static void submit(ShaderProgram program, boolean pack, float[] drawn, float[] uvs, int[] faceOf, int at, byte[] colors, float[] color)
        {
            BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

            for (int i = 0; i < at; i++)
            {
                /* Twice the side is added to the u for the own program, which reads the side from there; the program of a pack reads the plain UV */
                builder.vertex(drawn[i * 3], drawn[i * 3 + 1], drawn[i * 3 + 2])
                    .color(colors == null ? channel(color[0]) : colors[i * 4] & 255, colors == null ? channel(color[1]) : colors[i * 4 + 1] & 255,
                        colors == null ? channel(color[2]) : colors[i * 4 + 2] & 255, colors == null ? channel(color[3]) : colors[i * 4 + 3] & 255)
                    .texture(uvs[i * 2] + (pack ? 0F : 2F * faceOf[i]), uvs[i * 2 + 1])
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

        /**
         * The side of the Faces mode a face of the shell is, by where its normal points in the space of the form: top is up, bottom down, and front, right, back
         * and left the horizontal ones as the cubic models name them (front is the negative Z). The axes of a vanilla cuboid are flipped and turn with every
         * bone, so the sides of a mob are fixed to the form and do not turn with its limbs.
         */
        private int sideOf(Collected cuboid, int face, Vector3f normal)
        {
            normal.set(OutlineShellBuilder.NORMALS[face][0], OutlineShellBuilder.NORMALS[face][1], OutlineShellBuilder.NORMALS[face][2]);
            cuboid.matrix.transformDirection(normal);
            this.toForm.transformDirection(normal);

            float x = Math.abs(normal.x);
            float y = Math.abs(normal.y);
            float z = Math.abs(normal.z);

            if (x >= y && x >= z)
            {
                return normal.x > 0F ? 1 : 3;
            }

            return y >= z ? (normal.y > 0F ? 4 : 5) : (normal.z > 0F ? 2 : 0);
        }

        /**
         * The faces of the shell that are made for a layer, for the cuboids a filter touches (a cuboid not in the map keeps all six): the minimum block size leaves out
         * a small cuboid enclosed by a larger one (the inner layer of a mob with a second layer around it), and omit inner faces a face whose center is inside another
         * cuboid (a joint between two).
         */
        private Map<Collected, boolean[]> filtered(OutlineGeometryStyle style, float grow)
        {
            Map<Collected, boolean[]> keep = new IdentityHashMap<>();

            if (style.minBlock() <= 0F && !style.omitInner())
            {
                return keep;
            }

            int count = this.cuboids.size();
            Matrix4f[] inverses = new Matrix4f[count];
            float[] largest = new float[count];

            for (int i = 0; i < count; i++)
            {
                Collected cuboid = this.cuboids.get(i);

                inverses[i] = new Matrix4f(cuboid.matrix).invert();
                largest[i] = Math.max(cuboid.box[3] - cuboid.box[0], Math.max(cuboid.box[4] - cuboid.box[1], cuboid.box[5] - cuboid.box[2]));
            }

            Vector3f point = new Vector3f();

            for (int i = 0; i < count; i++)
            {
                Collected cuboid = this.cuboids.get(i);
                boolean[] faces = new boolean[OutlineShellBuilder.NORMALS.length];

                Arrays.fill(faces, true);

                if (style.minBlock() > 0F && largest[i] < style.minBlock() && this.enclosed(i, inverses, largest, point))
                {
                    Arrays.fill(faces, false);
                }
                else if (style.omitInner())
                {
                    for (int face = 0; face < faces.length; face++)
                    {
                        faces[face] = !this.buried(i, face, grow, inverses, point);
                    }
                }

                keep.put(cuboid, faces);
            }

            return keep;
        }

        /** Whether all the corners of a cuboid are inside (or on the boundary of) a larger one. */
        private boolean enclosed(int index, Matrix4f[] inverses, float[] largest, Vector3f point)
        {
            Collected cuboid = this.cuboids.get(index);

            for (int other = 0; other < this.cuboids.size(); other++)
            {
                if (other == index || largest[other] <= largest[index])
                {
                    continue;
                }

                boolean inside = true;

                for (int bits = 0; bits < 8 && inside; bits++)
                {
                    point.set((bits & 1) == 0 ? cuboid.box[0] / 16F : cuboid.box[3] / 16F, (bits & 2) == 0 ? cuboid.box[1] / 16F : cuboid.box[4] / 16F, (bits & 4) == 0 ? cuboid.box[2] / 16F : cuboid.box[5] / 16F);
                    cuboid.matrix.transformPosition(point);
                    inverses[other].transformPosition(point);

                    inside = within(point, this.cuboids.get(other).box, -EPSILON);
                }

                if (inside)
                {
                    return true;
                }
            }

            return false;
        }

        /** Whether the center of a face of the shell of a cuboid is strictly inside another cuboid. */
        private boolean buried(int index, int face, float grow, Matrix4f[] inverses, Vector3f point)
        {
            Collected cuboid = this.cuboids.get(index);
            int axis = OutlineShellBuilder.NORMALS[face][0] != 0F ? 0 : OutlineShellBuilder.NORMALS[face][1] != 0F ? 1 : 2;
            boolean max = OutlineShellBuilder.NORMALS[face][axis] > 0F;

            point.set((cuboid.box[0] + cuboid.box[3]) / 32F, (cuboid.box[1] + cuboid.box[4]) / 32F, (cuboid.box[2] + cuboid.box[5]) / 32F);
            point.setComponent(axis, (max ? cuboid.box[3 + axis] : cuboid.box[axis]) / 16F + (max ? grow : -grow));
            cuboid.matrix.transformPosition(point);

            Vector3f local = new Vector3f();

            for (int other = 0; other < this.cuboids.size(); other++)
            {
                if (other != index && within(inverses[other].transformPosition(local.set(point)), this.cuboids.get(other).box, EPSILON))
                {
                    return true;
                }
            }

            return false;
        }

        /** Whether a point (in blocks) is inside a box (in sixteenths), with a margin: positive for strictly inside, negative to accept the boundary. */
        private static boolean within(Vector3f point, float[] box, float margin)
        {
            return point.x > box[0] / 16F + margin && point.x < box[3] / 16F - margin
                && point.y > box[1] / 16F + margin && point.y < box[4] / 16F - margin
                && point.z > box[2] / 16F + margin && point.z < box[5] / 16F - margin;
        }

        /** The value of a channel of the four corners of a face (around it) at {@code s}, {@code t} between them. */
        private static float bilerp(float[][] corners, int channel, float s, float t)
        {
            float bottom = corners[0][channel] + (corners[1][channel] - corners[0][channel]) * s;
            float top = corners[3][channel] + (corners[2][channel] - corners[3][channel]) * s;

            return bottom + (top - bottom) * t;
        }

        private static int channel(float value)
        {
            return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
        }
    }

    /**
     * A cuboid with the matrix of the part that drew it, its box in the units of the model (sixteenths of a block) and the UV of the four corners of each of the six faces of the
     * shell, as the shell shows them (those of the opposite face), or {@code null} when the cuboid has no quads to read.
     */
    private record Collected(Matrix4f matrix, float[] box, float[][][] uv, RenderLayer layer)
    {
        /** The faces of the shell as {@code OutlineShellBuilder} orders them: the axis their normal is along and whether they stand at the maximum. */
        private static final int[][] FACES = {{2, 0}, {0, 1}, {2, 1}, {0, 0}, {1, 1}, {1, 0}};
        /** The face on the other side. */
        private static final int[] OPPOSITE = {2, 3, 0, 1, 5, 4};
        private static final float EPSILON = 1.0E-3F;

        static Collected of(ModelPart.Cuboid cuboid, Matrix4f matrix, RenderLayer layer)
        {
            ModelPart.Quad[] quads = ((ModelPartCuboidAccessor) cuboid).bbs$sides();
            float[] box = {cuboid.minX, cuboid.minY, cuboid.minZ, cuboid.maxX, cuboid.maxY, cuboid.maxZ};

            if (quads == null || quads.length == 0)
            {
                return new Collected(matrix, box, null, layer);
            }

            /* The vertices include the dilation of the cuboid (armor, outer layers), which the fields of the box do not */
            box = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

            for (ModelPart.Quad quad : quads)
            {
                for (ModelPart.Vertex vertex : quad.vertices)
                {
                    box[0] = Math.min(box[0], vertex.pos.x);
                    box[1] = Math.min(box[1], vertex.pos.y);
                    box[2] = Math.min(box[2], vertex.pos.z);
                    box[3] = Math.max(box[3], vertex.pos.x);
                    box[4] = Math.max(box[4], vertex.pos.y);
                    box[5] = Math.max(box[5], vertex.pos.z);
                }
            }

            /* The quad of each face, found by where its vertices stand and not by the direction the game gives it (the axes of the model are flipped) */
            ModelPart.Quad[] byFace = new ModelPart.Quad[FACES.length];

            for (ModelPart.Quad quad : quads)
            {
                for (int face = 0; face < FACES.length; face++)
                {
                    int axis = FACES[face][0];
                    float at = FACES[face][1] == 1 ? box[3 + axis] : box[axis];
                    boolean all = true;

                    for (ModelPart.Vertex vertex : quad.vertices)
                    {
                        all &= Math.abs(component(vertex.pos, axis) - at) < EPSILON;
                    }

                    if (all)
                    {
                        byFace[face] = quad;
                    }
                }
            }

            float[][][] uv = new float[FACES.length][4][2];

            for (int face = 0; face < FACES.length; face++)
            {
                ModelPart.Quad behind = byFace[OPPOSITE[face]];

                if (behind == null)
                {
                    continue;
                }

                for (int corner = 0; corner < 4; corner++)
                {
                    int[] pick = OutlineShellBuilder.CORNERS[face][corner];
                    ModelPart.Vertex match = null;

                    /* The vertex of the face behind that stands at the same place seen along the normal: the same two coordinates */
                    for (ModelPart.Vertex vertex : behind.vertices)
                    {
                        boolean same = true;

                        for (int axis = 0; axis < 3; axis++)
                        {
                            if (axis != FACES[face][0])
                            {
                                same &= Math.abs(component(vertex.pos, axis) - (pick[axis] == 0 ? box[axis] : box[3 + axis])) < EPSILON;
                            }
                        }

                        if (same)
                        {
                            match = vertex;
                        }
                    }

                    if (match != null)
                    {
                        uv[face][corner][0] = match.u;
                        uv[face][corner][1] = match.v;
                    }
                }
            }

            return new Collected(matrix, box, uv, layer);
        }

        private static float component(Vector3f vector, int axis)
        {
            return axis == 0 ? vector.x : axis == 1 ? vector.y : vector.z;
        }
    }
}
