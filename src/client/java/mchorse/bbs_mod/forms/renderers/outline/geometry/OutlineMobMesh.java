package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.Spots;
import mchorse.bbs_mod.cubic.round.CubeRounding;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryQuads;
import mchorse.bbs_mod.modifiers.geometry.mesh.QuadSink;
import mchorse.bbs_mod.modifiers.geometry.mesh.ShellSpace;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Mesh builder and triangle submitter for {@link OutlineMobShells}.
 */
final class OutlineMobMesh
{
    /** The faces of the shells, of the ones that are cut too. */
    private static final GeometryQuads QUADS = new GeometryQuads("shell");
    /** The overlay of a face with no holes. */
    private static final int[] PLAIN = {OverlayTexture.DEFAULT_UV, OverlayTexture.DEFAULT_UV, OverlayTexture.DEFAULT_UV, OverlayTexture.DEFAULT_UV};

    /** The triangles as they are made: a face that is cut has more of them. */
    private static final class Writer
    {
        private final Matrix4f toForm;
        private final boolean inFormToo;
        private float[] drawn;
        private float[] uvs;
        private float[] normals;
        private float[] inForm;
        private int[] faceOf;
        /** Where they are on the picture of the holes, or the plain overlay. */
        private int[] spots;
        private int at;
        private final Vector3f position = new Vector3f();
        private final Vector3f normal = new Vector3f();

        private Writer(Matrix4f toForm, boolean inFormToo, int vertices)
        {
            this.toForm = toForm;
            this.inFormToo = inFormToo;
            this.drawn = new float[vertices * 3];
            this.uvs = new float[vertices * 2];
            this.normals = new float[vertices * 3];
            this.inForm = inFormToo ? new float[vertices * 3] : null;
            this.faceOf = new int[vertices];
            this.spots = new int[vertices];
        }

        private void grow()
        {
            int size = this.faceOf.length * 2;

            this.drawn = Arrays.copyOf(this.drawn, size * 3);
            this.uvs = Arrays.copyOf(this.uvs, size * 2);
            this.normals = Arrays.copyOf(this.normals, size * 3);
            this.inForm = this.inFormToo ? Arrays.copyOf(this.inForm, size * 3) : null;
            this.faceOf = Arrays.copyOf(this.faceOf, size);
            this.spots = Arrays.copyOf(this.spots, size);
        }

        /**
         * @param quad    the four corners of what is left of a face: where each one is, its normal, its texture, and where it was before anything moved it
         * @param spots   where the corners are on the picture of the holes, or their plain overlay
         * @param upwards whether it is lit from above, whatever way it faces
         */
        private void quad(Matrix4f matrix, float[][] quad, int[] spots, int side, boolean mirrored, boolean upwards)
        {
            if (this.at + OutlineShellBuilder.TRIANGLES.length > this.faceOf.length)
            {
                this.grow();
            }

            for (int t = 0; t < OutlineShellBuilder.TRIANGLES.length; t++)
            {
                int from = OutlineShellBuilder.TRIANGLES[mirrored ? OutlineShellBuilder.TRIANGLES.length - 1 - t : t];
                float[] corner = quad[from];

                matrix.transformPosition(this.position.set(corner[0], corner[1], corner[2]));
                this.normal.set(corner[3], corner[4], corner[5]);

                if (!upwards)
                {
                    matrix.transformDirection(this.normal).normalize();
                }

                this.faceOf[this.at] = side;
                this.spots[this.at] = spots[from];
                this.uvs[this.at * 2] = corner[6];
                this.uvs[this.at * 2 + 1] = corner[7];
                put(this.drawn, this.at, this.position);
                put(this.normals, this.at, upwards ? this.normal.set(0F, 1F, 0F) : this.normal);

                if (this.inFormToo)
                {
                    /* The colors of a gradient are measured at rest, or it would slide over the mob */
                    matrix.transformPosition(this.position.set(corner[8], corner[9], corner[10]));
                    put(this.inForm, this.at, this.toForm.transformPosition(this.position));
                }

                this.at += 1;
            }
        }

        private static void put(float[] values, int at, Vector3f value)
        {
            values[at * 3] = value.x;
            values[at * 3 + 1] = value.y;
            values[at * 3 + 2] = value.z;
        }
    }

    static OutlineMobShells.Scope.Mesh build(Matrix4f toForm, List<OutlineMobCuboid> cuboids, float grow, Map<OutlineMobCuboid, boolean[]> keep, boolean inFormToo, boolean luminous)
    {
        HoleBatch holes = Holes.areSupportedByBlocks() ? new HoleBatch() : null;
        boolean upwards = OutlineGeometryPaint.upNormals(luminous);
        Writer writer = new Writer(toForm, inFormToo, Math.max(1, cuboids.size()) * OutlineShellBuilder.NORMALS.length * OutlineShellBuilder.TRIANGLES.length);
        Vector3f normal = new Vector3f();

        for (OutlineMobCuboid cuboid : cuboids)
        {
            float gx = cuboid.box[3] - cuboid.box[0] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float gy = cuboid.box[4] - cuboid.box[1] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float gz = cuboid.box[5] - cuboid.box[2] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float[][] bounds = {
                {cuboid.box[0] / 16F - gx, cuboid.box[1] / 16F - gy, cuboid.box[2] / 16F - gz},
                {cuboid.box[3] / 16F + gx, cuboid.box[4] / 16F + gy, cuboid.box[5] / 16F + gz}
            };

            Matrix4f matrix = cuboid.around(grow);
            boolean mirrored = matrix.determinant() < 0F;
            boolean[] kept = keep.get(cuboid);
            GeometryQuads.Run run = cuboid.deform == null ? null : QUADS.run(cuboid.deform, new ShellSpace(cuboid.bounds(), grow));
            GeometryQuads.Apart told = run == null || holes == null ? null : run.apart();
            CubeRounding rounding = cuboid.rounding == null ? null : cuboid.rounding.grown(grow);

            for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
            {
                if (kept != null && !kept[face])
                {
                    continue;
                }

                int side = sideOf(toForm, matrix, face, normal);
                float[][] corners = new float[4][11];

                for (int k = 0; k < 4; k++)
                {
                    int[] pick = OutlineShellBuilder.CORNERS[face][k];

                    for (int axis = 0; axis < 3; axis++)
                    {
                        corners[k][axis] = bounds[pick[axis]][axis];
                        corners[k][axis + 3] = -OutlineShellBuilder.NORMALS[face][axis];
                        corners[k][axis + 8] = corners[k][axis];
                    }

                    if (cuboid.uv != null)
                    {
                        corners[k][6] = cuboid.uv[face][k][0];
                        corners[k][7] = cuboid.uv[face][k][1];
                    }
                }

                for (float[][] part : rounding == null ? List.<float[][]>of(corners) : round(rounding, corners, OutlineMobCuboid.sideOf(face)))
                {
                    if (run == null)
                    {
                        writer.quad(matrix, part, PLAIN, side, mirrored, upwards);
                    }
                    else
                    {
                        deform(run, told, holes, part, (quad, spots) -> writer.quad(matrix, quad, spots, side, mirrored, upwards));
                    }
                }
            }
        }

        return new OutlineMobShells.Scope.Mesh(writer.drawn, writer.uvs, writer.normals, writer.faceOf, writer.inForm, writer.at, holes == null || holes.isEmpty() ? null : new ShellHoles(writer.spots, holes.toHoles()));
    }

    /** @return the faces a side of a shell is made of once its edges are rounded, as {@link Writer#quad} takes them */
    private static List<float[][]> round(CubeRounding rounding, float[][] corners, int side)
    {
        List<float[][]> parts = new ArrayList<>();

        for (CubeRounding.Point[] face : rounding.face(new Vector3f(corners[0]), new Vector3f(corners[1]), new Vector3f(corners[3]), side))
        {
            float[][] part = new float[4][11];

            for (int k = 0; k < 4; k++)
            {
                CubeRounding.Point point = face[k];
                float[] corner = part[k];

                for (int axis = 0; axis < 3; axis++)
                {
                    corner[axis] = point.position().get(axis);
                    /* The normals of a shell point into it */
                    corner[axis + 3] = -point.normal().get(axis);
                    corner[axis + 8] = corner[axis];
                }

                for (int uv = 6; uv < 8; uv++)
                {
                    float from = corners[0][uv] + (corners[1][uv] - corners[0][uv]) * point.along();
                    float to = corners[3][uv] + (corners[2][uv] - corners[3][uv]) * point.along();

                    corner[uv] = from + (to - from) * point.across();
                }
            }

            parts.add(part);
        }

        return parts;
    }

    /**
     * Gives a face of a shell once the points of its cuboid are moved, four corners at a time, with where they are on the picture of the holes.
     *
     * @param apart what it loses, or {@code null}
     * @param holes gets it
     */
    private static void deform(GeometryQuads.Run run, GeometryQuads.Apart apart, HoleBatch holes, float[][] corners, BiConsumer<float[][], int[]> out)
    {
        float[][] quad = new float[4][];
        int[] places = PLAIN.clone();
        int[] count = {0};

        for (int k = 0; k < 4; k++)
        {
            float[] corner = corners[k];

            run.corner(k, new Vector3f(corner[0], corner[1], corner[2]), new Vector3f(corner[3], corner[4], corner[5]), corner[6], corner[7]);
        }

        Spots spots = apart == null ? null : holes.spotsOf(apart.fitting(), OverlayTexture.DEFAULT_UV);
        QuadSink sink = (x, y, z, normalX, normalY, normalZ, weights) ->
        {
            float[] corner = {x, y, z, normalX, normalY, normalZ, 0F, 0F, 0F, 0F, 0F};

            for (int value = 6; value < corner.length; value++)
            {
                for (int k = 0; k < 4; k++)
                {
                    corner[value] += corners[k][value] * weights[k];
                }
            }

            quad[count[0]] = corner;
            places[count[0]] = spots == null ? OverlayTexture.DEFAULT_UV : spots.at(weights);
            count[0] = (count[0] + 1) % 4;

            if (count[0] == 0)
            {
                out.accept(quad, places);
            }
        };

        run.write(sink);
    }

    static BuiltBuffer maskBuffer(OutlineMobShells.Scope.Mesh mesh)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (int i = 0; i < mesh.at(); i++)
        {
            builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                .color(255, 255, 255, 255)
                .texture(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                .overlay(ShellHoles.overlayOf(mesh.holes(), i))
                .light(0)
                .normal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2])
                .next();
        }

        return builder.endNullable();
    }

    static void drawTwoPass(ShaderProgram program, OutlineGeometryStyle style, int image, int white, float[] drawn, float[] imageUv, float[] gradientUv, OutlineGradient spread, int[] faceOf, int at, byte[] sides, float[] solid, float[] normals, int light, float alpha, ShellHoles holes)
    {
        OutlineTextureMode mode = style.textureMode();
        float[] plain = {1F, 1F, 1F, alpha};
        int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
        float[] blendColor = new float[4];
        boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        GL11.glGetFloatv(0x8005, blendColor);

        try
        {
            if (mode == OutlineTextureMode.MULTIPLY)
            {
                RenderSystem.setShaderTexture(0, image);
                submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, light, holes);

                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                RenderSystem.depthMask(false);
                RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
                submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE, holes);

                return;
            }

            if (gradientUv != null)
            {
                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, light, holes);
            }
            else
            {
                RenderSystem.setShaderTexture(0, white);
                submit(program, true, drawn, imageUv, faceOf, at, sides, solid, normals, light, holes);
            }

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
            submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE, holes);
        }
        finally
        {
            RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
            GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3]);
            RenderSystem.depthMask(mask);
        }
    }

    static void submit(ShaderProgram program, boolean pack, float[] drawn, float[] uvs, int[] faceOf, int at, byte[] colors, float[] color, float[] normals, int light, ShellHoles holes)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (int i = 0; i < at; i++)
        {
            builder.vertex(drawn[i * 3], drawn[i * 3 + 1], drawn[i * 3 + 2])
                .color(
                    colors == null ? channel(color[0]) : colors[i * 4] & 255,
                    colors == null ? channel(color[1]) : colors[i * 4 + 1] & 255,
                    colors == null ? channel(color[2]) : colors[i * 4 + 2] & 255,
                    colors == null ? channel(color[3]) : colors[i * 4 + 3] & 255
                )
                .texture(uvs[i * 2] + (pack ? 0F : 2F * faceOf[i]), uvs[i * 2 + 1])
                .overlay(ShellHoles.overlayOf(holes, i))
                .light(light)
                .normal(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2])
                .next();
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.setShader(() -> program);

            LightmapTextureManager manager = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();
            boolean lit = light != LightmapTextureManager.MAX_LIGHT_COORDINATE;

            if (lit)
            {
                manager.enable();
            }

            try
            {
                /* A framebuffer form being filled: the effect programs write (or darken) its second attachment and keep the alpha of the buffer (see FramebufferEmission) */
                FramebufferEmission.onProgram(program);
                ShellHoles.during(holes, program, () -> BufferRenderer.drawWithGlobalProgram(built));
                FramebufferEmission.afterDraw();
            }
            finally
            {
                if (lit)
                {
                    manager.disable();
                }
            }
        }
    }

    static int channel(float value)
    {
        return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
    }

    private static int sideOf(Matrix4f toForm, Matrix4f matrix, int face, Vector3f normal)
    {
        normal.set(OutlineShellBuilder.NORMALS[face][0], OutlineShellBuilder.NORMALS[face][1], OutlineShellBuilder.NORMALS[face][2]);
        matrix.transformDirection(normal);
        toForm.transformDirection(normal);

        float x = Math.abs(normal.x);
        float y = Math.abs(normal.y);
        float z = Math.abs(normal.z);

        if (x >= y && x >= z)
        {
            return normal.x > 0F ? 1 : 3;
        }

        return y >= z ? (normal.y > 0F ? 4 : 5) : (normal.z > 0F ? 2 : 0);
    }

    private OutlineMobMesh()
    {}
}
