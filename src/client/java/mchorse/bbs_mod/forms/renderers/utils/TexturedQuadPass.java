package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL13;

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
        PoseStack drawStack = SoftFlatDraw.copyOf(spec.matrices());

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(
            spec.color().a, spec.noshadingOpacity(), spec.ui(), spec.picking(), false, false,
            () -> faceDistanceSq(drawStack, spec.quadXY()),
            () -> drawQuad(DefaultVertexFormat.ENTITY, BBSShaders.modelPipeline, drawStack, spec)))
        {
            return;
        }

        Runnable draw = () -> drawQuad(spec.format(), spec.pipeline(), drawStack, spec);

        /* A soft quad is drawn later, back to front, sorted by where the camera looks at its face; it does not write depth. */
        if (!SoftFlatDraw.tryDefer(spec.color().a, spec.ui(), spec.picking(), false, () -> faceDistanceSq(drawStack, spec.quadXY()), draw))
        {
            draw.run();
        }
    }

    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private static double faceDistanceSq(PoseStack drawStack, float[] quadXY)
    {
        Matrix4f eye = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(drawStack.last().pose());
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

    private static void drawQuad(VertexFormat format, RenderPipeline pipeline, PoseStack matrices, Spec spec)
    {
        Texture texture = spec.texture();

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);

        if (spec.applyFilter())
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(texture.id);
            texture.setFilterMipmap(spec.linear(), spec.mipmap());
        }

        if (spec.captureOutline())
        {
            ModelOutlineRenderer.get().captureLayer(() -> buildQuad(format, matrices, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light()));
            spec.colors().run(() -> ImmediateDraw.draw(buildQuad(format, matrices, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light()), pipeline));
        }
        else if (pipeline == BBSShaders.getModelCapturePipeline())
        {
            /* Match model children: retain the capture's blend state and bind the albedo program explicitly. */
            BufferBuilder builder = buildQuadBuilder(format, matrices, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light());

            spec.colors().run(() -> ImmediateDraw.draw(builder.buildOrThrow(), BBSShaders.modelPipeline, BBSShaders.getModelCapture(), true));
        }
        else
        {
            BufferBuilder builder = buildQuadBuilder(format, matrices, spec.color(), spec.quadXY(), spec.uvXY(), spec.overlay(), spec.light());
            RenderType layer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_billboard", pipeline);

            spec.colors().run(() -> Draw.flush(builder, layer));
        }

        if (spec.applyFilter())
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            texture.setFilterMipmap(false, false);
        }
    }

    private static MeshData buildQuad(VertexFormat format, PoseStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        return buildQuadBuilder(format, matrices, color, quadXY, uvXY, overlay, light).buildOrThrow();
    }

    private static BufferBuilder buildQuadBuilder(VertexFormat format, PoseStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        Matrix4f matrix = matrices.last().pose();
        PoseStack.Pose entry = matrices.last();

        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, format);

        /* Front */
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, 1F);
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, 1F);
        fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, 1F);

        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, 1F);
        fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, 1F);
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, 1F);

        /* Back */
        fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, -1F);
        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, -1F);
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, -1F);

        fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, -1F);
        fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, -1F);
        fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, -1F);

        return builder;
    }

    private static VertexConsumer fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float x, float y, Color color, float u, float v, int overlay, int light, PoseStack.Pose entry, float nz)
    {
        if (format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
        {
            return consumer.addVertex(matrix, x, y, 0F).setUv(u, v).setLight(light).setColor(color.r, color.g, color.b, color.a);
        }

        if (format == DefaultVertexFormat.POSITION_TEX_COLOR)
        {
            return consumer.addVertex(matrix, x, y, 0F).setUv(u, v).setColor(color.r, color.g, color.b, color.a);
        }

        return consumer.addVertex(matrix, x, y, 0F).setColor(color.r, color.g, color.b, color.a).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(entry, 0F, 0F, nz);
    }

    private TexturedQuadPass()
    {}

    public record Spec(
        VertexFormat format,
        Texture texture,
        RenderPipeline pipeline,
        PoseStack matrices,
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
