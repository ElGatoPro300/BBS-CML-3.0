package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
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

    static BuiltBuffer maskBuffer(OutlineMobShells.Scope.Mesh mesh)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);

        for (int i = 0; i < mesh.at(); i++)
        {
            builder.vertex(mesh.drawn()[i * 3], mesh.drawn()[i * 3 + 1], mesh.drawn()[i * 3 + 2])
                .color(255, 255, 255, 255)
                .texture(mesh.uvs()[i * 2], mesh.uvs()[i * 2 + 1])
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(0)
                .normal(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2])
                .next();
        }

        return builder.endNullable();
    }

    static void drawTwoPass(ShaderProgram program, OutlineGeometryStyle style, int image, int white, float[] drawn, float[] imageUv, float[] gradientUv, OutlineGradient spread, int[] faceOf, int at, byte[] sides, float[] solid, float[] normals, int light, float alpha)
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
                submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, light);

                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                RenderSystem.depthMask(false);
                RenderSystem.blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
                submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE);

                return;
            }

            if (gradientUv != null)
            {
                RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                submit(program, true, drawn, gradientUv, faceOf, at, null, plain, normals, light);
            }
            else
            {
                RenderSystem.setShaderTexture(0, white);
                submit(program, true, drawn, imageUv, faceOf, at, sides, solid, normals, light);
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
            submit(program, true, drawn, imageUv, faceOf, at, null, plain, normals, LightmapTextureManager.MAX_LIGHT_COORDINATE);
        }
        finally
        {
            RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
            GL14.glBlendColor(blendColor[0], blendColor[1], blendColor[2], blendColor[3]);
            RenderSystem.depthMask(mask);
        }
    }

    static void submit(ShaderProgram program, boolean pack, float[] drawn, float[] uvs, int[] faceOf, int at, byte[] colors, float[] color, float[] normals, int light)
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
                .overlay(OverlayTexture.DEFAULT_UV)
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
                BufferRenderer.drawWithGlobalProgram(built);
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

    private static float bilerp(float[][] corners, int channel, float s, float t)
    {
        float bottom = corners[0][channel] + (corners[1][channel] - corners[0][channel]) * s;
        float top = corners[3][channel] + (corners[2][channel] - corners[3][channel]) * s;

        return bottom + (top - bottom) * t;
    }

    private OutlineMobMesh()
    {}
}
