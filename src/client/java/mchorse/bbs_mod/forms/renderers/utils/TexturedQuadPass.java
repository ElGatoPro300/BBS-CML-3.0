package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL13;

import java.util.function.Supplier;

/**
 * Shared double-sided textured quad draw pass with soft transparency deferral,
 * Iris post-composite support, color effects, and optional outline capture.
 */
public final class TexturedQuadPass
{
    /* Pulls the sort key of a face toward the camera so a soft mesh nearly coplanar with it is drawn before it. */
    private static final double SOFT_FACE_NEAR_BIAS = 0.05D;

    public static void submit(Spec spec)
    {
        MatrixStack drawStack = SoftFlatDraw.copyOf(spec.matrices());

        if (spec.captureOutline())
        {
            /* Capture while the parent's outline scope is active, even if the color draw is deferred. */
            ModelOutlineRenderer.get().captureLayer(() ->
            {
                RenderSystem.setShaderTexture(0, spec.texture().id);

                return buildQuad(spec.format(), drawStack, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light());
            });
        }

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(
            spec.color().a, spec.noshadingOpacity(), spec.ui(), spec.picking(), false, false,
            () -> faceDistanceSq(drawStack, spec.quadXY()),
            () -> drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, drawStack, spec)))
        {
            return;
        }

        Runnable draw = () -> drawQuad(spec.format(), spec.shader(), drawStack, spec);

        /* A soft quad is drawn later, back to front, sorted by where the camera looks at its face; it does not write depth. */
        if (!SoftFlatDraw.tryDefer(spec.color().a, spec.ui(), spec.picking(), false, () -> faceDistanceSq(drawStack, spec.quadXY()), draw))
        {
            draw.run();
        }
    }

    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private static double faceDistanceSq(MatrixStack drawStack, float[] quadXY)
    {
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(drawStack.peek().getPositionMatrix());
        Vector3f p1 = eye.transformPosition(new Vector3f(quadXY[0], quadXY[1], 0F));
        Vector3f p2 = eye.transformPosition(new Vector3f(quadXY[2], quadXY[3], 0F));
        Vector3f p3 = eye.transformPosition(new Vector3f(quadXY[4], quadXY[5], 0F));

        return SoftSortKey.faceDistanceSq(
            new double[] {p1.x, p1.y, p1.z},
            new double[] {p2.x - p1.x, p2.y - p1.y, p2.z - p1.z},
            new double[] {p3.x - p1.x, p3.y - p1.y, p3.z - p1.z},
            new double[] {0D, 0D, 0D},
            new double[] {0D, 0D, -1D},
            SOFT_FACE_NEAR_BIAS
        );
    }

    private static void drawQuad(VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, Spec spec)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        Texture texture = spec.texture();

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);
        RenderSystem.setShader(shader);

        if (spec.applyFilter())
        {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            RenderSystem.bindTexture(texture.id);
            texture.setFilterMipmap(spec.linear(), spec.mipmap());
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();
        spec.colors().buffer(buildQuad(format, matrices, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light()));

        if (spec.applyFilter())
        {
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            texture.setFilterMipmap(false, false);
        }

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
    }

    private static BuiltBuffer buildQuad(VertexFormat format, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        Matrix3f normal = matrices.peek().getNormalMatrix();

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, format);

        /* Front */
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, normal, 1F).next();
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, normal, 1F).next();
        fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, normal, 1F).next();

        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, normal, 1F).next();
        fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, normal, 1F).next();
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, normal, 1F).next();

        /* Back */
        fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, normal, -1F).next();
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, normal, -1F).next();
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, normal, -1F).next();

        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, normal, -1F).next();
        fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, normal, -1F).next();
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, normal, -1F).next();

        return builder.end();
    }

    private static VertexConsumer fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float x, float y, Color color, float u, float v, int overlay, int light, Matrix3f normal, float nz)
    {
        if (format == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).light(light).color(color.r, color.g, color.b, color.a);
        }

        if (format == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).color(color.r, color.g, color.b, color.a);
        }

        return consumer.vertex(matrix, x, y, 0F).color(color.r, color.g, color.b, color.a).texture(u, v).overlay(overlay).light(light).normal(normal, 0F, 0F, nz);
    }

    private TexturedQuadPass()
    {}

    public record Spec(
        VertexFormat format,
        Texture texture,
        Supplier<ShaderProgram> shader,
        MatrixStack matrices,
        Color color,
        float[] quadXY,
        float[] uvXY,
        int overlay,
        int light,
        boolean ui,
        boolean picking,
        boolean noshadingOpacity,
        boolean applyFilter,
        boolean linear,
        boolean mipmap,
        boolean captureOutline,
        FormColorDraw colors
    )
    {}
}
