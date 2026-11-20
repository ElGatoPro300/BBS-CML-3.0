package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

public class BillboardFormRenderer<T extends BillboardForm> extends FormRenderer<T>
{
    /* Pulls the sort key of a face toward the camera so a soft mesh nearly coplanar with it is drawn before it. */
    private static final double SOFT_FACE_NEAR_BIAS = 0.05D;

    private static final Quad quad = new Quad();
    private static final Quad uvQuad = new Quad();

    private static final Matrix4f matrix = new Matrix4f();

    public BillboardFormRenderer(T form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        PoseStack stack = new PoseStack();

        stack.pushPose();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 1.5F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        VertexFormat format = DefaultVertexFormat.ENTITY;

        this.renderModel(format, BBSShaders.modelPipeline,
            stack,
            OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, Colors.WHITE,
            context.getTransition(), true, false
        );

        stack.popPose();
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        boolean shading = this.form.shading.get();

        if (BBSRendering.isIrisWorldShadersEnabled())
        {
            shading = true;
        }

        VertexFormat format = shading || !context.isPicking() ? DefaultVertexFormat.ENTITY : DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        RenderPipeline pipeline = context.isPicking()
            ? (shading ? BBSShaders.pickerBillboardPipeline : BBSShaders.pickerBillboardNoShadingPipeline)
            : (shading ? BBSShaders.modelPipeline : RenderPipelines.ENTITY_TRANSLUCENT_EMISSIVE);

        if (context.captureAlbedo && !context.isPicking())
        {
            pipeline = BBSShaders.getModelCapturePipeline();
        }

        int light = context.isPicking() ? context.getPickingIndex() : context.light;
        boolean inventory = context.type == FormRenderType.ITEM_INVENTORY && !context.framebufferContent;
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        try
        {
            if (inventory)
            {
                /* Iris can leave culling disabled: the opposite normal of the coincident back face would darken the icon. */
                GL11.glCullFace(GL11.GL_BACK);
                GlStateManager._enableCull();
            }

            this.renderModel(format, pipeline, context.stack, context.overlay, light, context.color, context.getTransition(), context.ui || inventory, context.isPicking());
        }
        finally
        {
            GL11.glCullFace(cullFace);

            if (culling)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }
        }
    }

    private void renderModel(VertexFormat format, RenderPipeline pipeline, PoseStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
    {
        Texture texture = this.getTexture(transition);

        if (texture == null || texture.width <= 0 || texture.height <= 0)
        {
            return;
        }

        float w = texture.width;
        float h = texture.height;
        float ow = w;
        float oh = h;

        /* TL = top left, BR = bottom right*/
        Vector4f crop = this.form.crop.get();
        float uvTLx = crop.x / w;
        float uvTLy = crop.y / h;
        float uvBRx = 1 - crop.z / w;
        float uvBRy = 1 - crop.w / h;

        uvQuad.p1.set(uvTLx, uvTLy, 0);
        uvQuad.p2.set(uvBRx, uvTLy, 0);
        uvQuad.p3.set(uvTLx, uvBRy, 0);
        uvQuad.p4.set(uvBRx, uvBRy, 0);

        float uvFinalTLx = uvTLx;
        float uvFinalTLy = uvTLy;
        float uvFinalBRx = uvBRx;
        float uvFinalBRy = uvBRy;

        if (this.form.resizeCrop.get())
        {
            uvFinalTLx = uvFinalTLy = 0F;
            uvFinalBRx = uvFinalBRy = 1F;

            w = w - crop.x - crop.z;
            h = h - crop.y - crop.w;
        }

        /* Calculate quad's size (vertices, not UV) */
        float ratioX = w > h ? h / w : 1F;
        float ratioY = h > w ? w / h : 1F;
        float TLx = (uvFinalTLx - 0.5F) * ratioY;
        float TLy = -(uvFinalTLy - 0.5F) * ratioX;
        float BRx = (uvFinalBRx - 0.5F) * ratioY;
        float BRy = -(uvFinalBRy - 0.5F) * ratioX;

        quad.p1.set(TLx, TLy, 0);
        quad.p2.set(BRx, TLy, 0);
        quad.p3.set(TLx, BRy, 0);
        quad.p4.set(BRx, BRy, 0);

        float offsetX = this.form.offsetX.get();
        float offsetY = this.form.offsetY.get();
        float rotation = this.form.rotation.get();

        if (offsetX != 0F || offsetY != 0F || rotation != 0F)
        {
            float centerX = (crop.x + (ow - crop.z)) / 2F / ow;
            float centerY = (crop.y + (oh - crop.w)) / 2F / ow;

            matrix.identity()
                .translate(centerX, centerY, 0)
                .rotateZ(MathUtils.toRad(rotation))
                .translate(offsetX / ow, offsetY / oh, 0)
                .translate(-centerX, -centerY, 0);

            uvQuad.transform(matrix);
        }

        this.renderQuad(format, texture, pipeline, matrices, overlay, light, overlayColor, ui, picking);
    }

    protected Texture getTexture(float transition)
    {
        Link link = this.form.texture.get();

        return link == null ? null : BBSModClient.getTextures().getTexture(link);
    }

    private void renderQuad(VertexFormat format, Texture texture, RenderPipeline pipeline, PoseStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
    {
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), matrices, picking);
        Color color = this.form.color.get().copy();

        color.mul(overlayColor);

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(matrices);
        }

        /* Everything the draw reads is copied: the quads are shared by every billboard and the stack belongs
         * to the caller, while a soft draw is replayed later. */
        PoseStack drawStack = new PoseStack();
        float[] quadXY = {quad.p1.x, quad.p1.y, quad.p2.x, quad.p2.y, quad.p3.x, quad.p3.y, quad.p4.x, quad.p4.y};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};
        boolean linear = this.form.linear.get();
        boolean mipmap = this.form.mipmap.get();

        drawStack.last().pose().set(matrices.last().pose());
        drawStack.last().normal().set(matrices.last().normal());

        Runnable draw = () -> this.drawQuad(format, texture, pipeline, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap);

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(color.a, this.form.noshadingOpacity.get(), ui, picking, false, false, () -> this.faceDistanceSq(drawStack, quadXY),
            () -> this.drawQuad(DefaultVertexFormat.ENTITY, texture, BBSShaders.modelPipeline, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap)))
        {
            return;
        }

        /* A soft billboard is drawn later, back to front, sorted by where the camera looks at its face. It does
         * not write depth, so it never hides a soft form that is almost at the same distance. */
        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> this.faceDistanceSq(drawStack, quadXY), draw))
        {
            draw.run();
        }
    }


    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private double faceDistanceSq(PoseStack drawStack, float[] quadXY)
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

    private void drawQuad(VertexFormat format, Texture texture, RenderPipeline pipeline, PoseStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light, boolean linear, boolean mipmap)
    {
        Matrix4f matrix = matrices.last().pose();
        PoseStack.Pose entry = matrices.last();


        BBSModClient.getTextures().bindTexture(texture);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture.id);
        texture.setFilterMipmap(linear, mipmap);
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, format);

        /* Front */
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, 1F);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, 1F);
        this.fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, 1F);

        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, 1F);
        this.fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, 1F);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, 1F);

        /* Back */
        this.fill(format, builder, matrix, quadXY[0], quadXY[1], color, uvXY[0], uvXY[1], overlay, light, entry, -1F);
        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, -1F);
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, -1F);

        this.fill(format, builder, matrix, quadXY[2], quadXY[3], color, uvXY[2], uvXY[3], overlay, light, entry, -1F);
        this.fill(format, builder, matrix, quadXY[6], quadXY[7], color, uvXY[6], uvXY[7], overlay, light, entry, -1F);
        this.fill(format, builder, matrix, quadXY[4], quadXY[5], color, uvXY[4], uvXY[5], overlay, light, entry, -1F);

        if (pipeline == BBSShaders.getModelCapturePipeline())
        {
            /* Match model children: retain the capture's blend state and bind the albedo program explicitly. */
            ImmediateDraw.draw(builder.buildOrThrow(), BBSShaders.modelPipeline, BBSShaders.getModelCapture(), true);
        }
        else
        {
            RenderType layer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_billboard", pipeline);

            Draw.flush(builder, layer);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        texture.setFilterMipmap(false, false);
    }

    private VertexConsumer fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float x, float y, Color color, float u, float v, int overlay, int light, PoseStack.Pose entry, float nz)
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
}
