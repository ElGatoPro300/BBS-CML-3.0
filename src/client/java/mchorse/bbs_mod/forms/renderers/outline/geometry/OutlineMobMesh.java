package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.List;
import java.util.Map;

/**
 * Mesh builder and triangle submitter for {@link OutlineMobShells}.
 */
final class OutlineMobMesh
{
    static OutlineMobShells.Scope.Mesh build(Matrix4f toForm, List<OutlineMobCuboid> cuboids, float grow, Map<OutlineMobCuboid, boolean[]> keep, boolean inFormToo, boolean luminous)
    {
        int perCuboid = OutlineShellBuilder.NORMALS.length * OutlineShellBuilder.TRIANGLES.length;
        float[] drawn = new float[cuboids.size() * perCuboid * 3];
        float[] uvs = new float[cuboids.size() * perCuboid * 2];
        float[] normals = new float[drawn.length];
        float[] inForm = inFormToo ? new float[drawn.length] : null;
        int[] faceOf = new int[cuboids.size() * perCuboid];
        int at = 0;
        Vector3f normal = new Vector3f();
        Vector3f position = new Vector3f();

        for (OutlineMobCuboid cuboid : cuboids)
        {
            float gx = cuboid.box[3] - cuboid.box[0] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float gy = cuboid.box[4] - cuboid.box[1] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float gz = cuboid.box[5] - cuboid.box[2] < 1.0E-3F ? Math.min(grow, OutlineMobShells.SLAB) : grow;
            float[][] bounds = {
                {cuboid.box[0] / 16F - gx, cuboid.box[1] / 16F - gy, cuboid.box[2] / 16F - gz},
                {cuboid.box[3] / 16F + gx, cuboid.box[4] / 16F + gy, cuboid.box[5] / 16F + gz}
            };

            boolean mirrored = cuboid.matrix.determinant() < 0F;
            boolean[] kept = keep.get(cuboid);

            for (int face = 0; face < OutlineShellBuilder.NORMALS.length; face++)
            {
                if (kept != null && !kept[face])
                {
                    continue;
                }

                int side = sideOf(toForm, cuboid.matrix, face, normal);
                float[][] corners = new float[4][5];
                float nx = 0F;
                float ny = 1F;
                float nz = 0F;

                if (!OutlineGeometryPaint.upNormals(luminous))
                {
                    normal.set(-OutlineShellBuilder.NORMALS[face][0], -OutlineShellBuilder.NORMALS[face][1], -OutlineShellBuilder.NORMALS[face][2]);
                    cuboid.matrix.transformDirection(normal).normalize();
                    nx = normal.x;
                    ny = normal.y;
                    nz = normal.z;
                }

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

                for (int t = 0; t < OutlineShellBuilder.TRIANGLES.length; t++)
                {
                    int corner = OutlineShellBuilder.TRIANGLES[mirrored ? OutlineShellBuilder.TRIANGLES.length - 1 - t : t];
                    float s = corner == 1 || corner == 2 ? 1F : 0F;
                    float v = corner >= 2 ? 1F : 0F;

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
                    normals[at * 3] = nx;
                    normals[at * 3 + 1] = ny;
                    normals[at * 3 + 2] = nz;

                    if (inFormToo)
                    {
                        toForm.transformPosition(position);
                        inForm[at * 3] = position.x;
                        inForm[at * 3 + 1] = position.y;
                        inForm[at * 3 + 2] = position.z;
                    }

                    at += 1;
                }
            }
        }

        return new OutlineMobShells.Scope.Mesh(drawn, uvs, normals, faceOf, inForm, at);
    }

    static MeshData maskBuffer(OutlineMobShells.Scope.Mesh mesh)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < mesh.at(); i++)
        {
            builder.addVertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                .setColor(255, 255, 255, 255)
                .setUv(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0)
                .setNormal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2]);
        }

        return builder.build();
    }

    static void drawTwoPass(GlProgram program, OutlineGeometryStyle style, int image, int white, float[] drawn, float[] imageUv, float[] gradientUv, OutlineGradient spread, int[] faceOf, int at, byte[] sides, float[] solid, float[] normals, int light, float alpha)
    {
        OutlineTextureMode mode = style.textureMode();
        float[] plain = {1F, 1F, 1F, alpha};
        boolean openGl = GlState.isOpenGl();
        int[] blend = openGl
            ? new int[] {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)}
            : null;
        /* The other backends keep the blend as an override of GlState: the one in place is given back as it was */
        BlendFunction overrideBlend = openGl ? null : GlState.getBlendFunctionOverride();
        float[] blendColor = new float[4];
        boolean mask = !openGl || GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

        if (openGl)
        {
            GL11.glGetFloatv(0x8005, blendColor);
        }

        try
        {
            if (mode == OutlineTextureMode.MULTIPLY)
            {
                ShaderDrawScope.setShaderTexture(0, image);
                submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, light);

                ShaderDrawScope.setShaderTexture(0, OutlineGradientTexture.of(spread));
                GlState._depthMask(false);
                GlState._blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);

                try (GlState.WriteScope writes = GlState.overrideWrites(false, null))
                {
                    submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, LightTexture.FULL_BRIGHT);
                }

                return;
            }

            if (gradientUv != null)
            {
                ShaderDrawScope.setShaderTexture(0, OutlineGradientTexture.of(spread));
                submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, light);
            }
            else
            {
                ShaderDrawScope.setShaderTexture(0, white);
                submit(program, true, drawn, imageUv, faceOf, at, sides, solid, normals, light);
            }

            GlState._depthMask(false);

            if (mode == OutlineTextureMode.ADD)
            {
                GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else if (mode == OutlineTextureMode.SCREEN)
            {
                GlState._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_COLOR, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else if (openGl)
            {
                GL14.glBlendColor(0F, 0F, 0F, style.textureMix());
                GlState._blendFuncSeparate(GL14.GL_CONSTANT_ALPHA, GL14.GL_ONE_MINUS_CONSTANT_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            }
            else
            {
                /* RenderPearl sets no blend constant (it stays 0): the mix goes in the alpha of the vertices, which the constant ignores on OpenGL */
                GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
                plain = new float[] {1F, 1F, 1F, style.textureMix()};
            }

            ShaderDrawScope.setShaderTexture(0, image);

            try (GlState.WriteScope writes = GlState.overrideWrites(false, null))
            {
                submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, LightTexture.FULL_BRIGHT);
            }
        }
        finally
        {
            if (openGl)
            {
                GlState._blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
                GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3]);
            }
            else
            {
                GlState.setBlendFunctionOverride(overrideBlend);
            }
            GlState._depthMask(mask);
        }
    }

    static void submit(GlProgram program, boolean pack, float[] drawn, float[] uvs, int[] faceOf, int at, byte[] colors, float[] color, float[] normals, int light)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < at; i++)
        {
            builder.addVertex(drawn[i * 3], drawn[i * 3 + 1], drawn[i * 3 + 2])
                .setColor(
                    colors == null ? channel(color[0]) : colors[i * 4] & 255,
                    colors == null ? channel(color[1]) : colors[i * 4 + 1] & 255,
                    colors == null ? channel(color[2]) : colors[i * 4 + 2] & 255,
                    colors == null ? channel(color[3]) : colors[i * 4 + 3] & 255
                )
                .setUv(uvs[i * 2] + (pack ? 0F : 2F * faceOf[i]), uvs[i * 2 + 1])
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2]);
        }

        MeshData built = builder.build();

        if (built != null)
        {
                        boolean lit = light != LightTexture.FULL_BRIGHT;

            if (lit)
            {
            }

            try
            {
            FramebufferEmission.onProgram(program);
                ImmediateDraw.draw(built, BBSShaders.pipelineOf(program), program, true);
            FramebufferEmission.afterDraw();
            }
            finally
            {
                if (lit)
                {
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

    private static float bilerp(float[][] corners, int channel, float s, float t)
    {
        float bottom = corners[0][channel] + (corners[1][channel] - corners[0][channel]) * s;
        float top = corners[3][channel] + (corners[2][channel] - corners[3][channel]) * s;

        return bottom + (top - bottom) * t;
    }

    private OutlineMobMesh()
    {}
}
