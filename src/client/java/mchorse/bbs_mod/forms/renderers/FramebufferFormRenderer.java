package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.FormColorDraw;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.util.Map;

public class FramebufferFormRenderer extends FormRenderer<FramebufferForm>
{
    private static final RenderPipeline PICK_COMPOSITE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/framebuffer_pick"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"))
            .withShaderDefine("BBS_PICK_TEXTURE")
            .withSampler("Sampler0")
            .withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.TRIANGLES)
            .build());

    private static final RenderPipeline COMPOSITE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/framebuffer"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withShaderDefine("BBS_FRAMEBUFFER")
            .withSampler("Sampler0")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.TRIANGLES)
            .build());
    /* Pulls the sort key of a face toward the camera so a soft mesh nearly coplanar with it is drawn before it. */
    private static final double SOFT_FACE_NEAR_BIAS = 0.05D;

    private static final Quad quad = new Quad();
    private static final Quad uvQuad = new Quad();

    private IEntity entity = new StubEntity();

    public FramebufferFormRenderer(FramebufferForm form)
    {
        super(form);
    }

    /**
     * Maps a point from offscreen ortho space ({@code setOrtho(-1, 1, 1, -1, …)}) to the
     * textured quad's local XY used in {@link #renderModel} — must match gizmo origins.
     */
    @Override
    protected void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        if (this.form.parts.getAll().isEmpty())
        {
            int size = 32;

            context.batcher.sizedIcon(Icons.PLAYER, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
        }
        else
        {
            MatrixStack stack = new MatrixStack();
            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            stack.push();

            this.applyTransforms(uiMatrix, context.getTransition());
            MatrixStackUtils.multiply(stack, uiMatrix);
            stack.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(180F));
            stack.peek().getNormalMatrix().getScale(Vectors.EMPTY_3F);
            stack.peek().getNormalMatrix().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

            this.renderBodyParts(new FormRenderingContext()
                .set(FormRenderType.ENTITY, this.entity, stack, LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, context.getTransition())
                .inUI());

            stack.pop();
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
        }
    }

    @Override
    public void renderBodyParts(FormRenderingContext context)
    {
        FramebufferPool pool = BBSModClient.getFramebuffers().getFormFramebuffers();
        Framebuffer framebuffer = pool.get(MathUtils.clamp(this.form.width.get(), 2, 4096), MathUtils.clamp(this.form.height.get(), 2, 4096));

        try
        {
            this.renderFramebuffer(context, framebuffer);
        }
        finally
        {
            pool.release(framebuffer);
        }
    }

    private void renderFramebuffer(FormRenderingContext context, Framebuffer framebuffer)
    {
        boolean shaderLighting = !context.ui && BBSRendering.isIrisWorldShadersEnabled() && !BBSRendering.isRenderingOffscreen();
        try (RenderPassState state = new RenderPassState())
        {
            BBSRendering.setProjectionMatrix(new Matrix4f().setOrtho(-1F, 1F, 1F, -1F, -500F, 500F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            context.stack.push();
            int light = context.light;
            boolean captureAlbedo = context.captureAlbedo;
            int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
            try
            {
                context.stack.peek().getPositionMatrix().identity();
                context.stack.peek().getNormalMatrix().identity();
                if (context.ui)
                {
                    /* Bake with frontal lights; the composite receives the rotating preview's lighting. */
                    FormLighting.get().framebuffer();
                    context.light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
                }
                /* Iris applies world lighting to the composite; vanilla bakes it into the children. */
                if (shaderLighting)
                {
                    context.light = LightmapTextureManager.MAX_LIGHT_COORDINATE;
                    context.captureAlbedo = true;
                }
                framebuffer.apply();
                GlStateManager._disableScissorTest();
                RenderSystem.disableScissorForRenderTypeDraws();
                GlStateManager._colorMask(true, true, true, true);
                GlStateManager._depthMask(true);
                GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {1F});
                GL11.glCullFace(GL11.GL_FRONT);
                GlStateManager._enableBlend();
                GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                BBSRendering.renderOffscreen(() ->
                {
                    if (context.isPicking())
                    {
                        StencilFormFramebuffer.withTarget(framebuffer, () -> super.renderBodyParts(context));
                    }
                    else
                    {
                        ModelOutlineRenderer.get().renderTarget(() -> super.renderBodyParts(context));
                    }
                });
            }
            finally
            {
                GL11.glCullFace(cullFace);
                context.light = light;
                context.captureAlbedo = captureAlbedo;
                context.stack.pop();
                RenderSystem.getModelViewStack().popMatrix();
            }
        }

        VertexFormat format = VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
        RenderPipeline pipeline = context.isPicking()
            ? PICK_COMPOSITE
            : (context.ui ? BBSShaders.modelPipeline : COMPOSITE);

        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        try
        {
            if (context.ui)
            {
                /* Coincident faces have opposite normals; only the visible face may shade the preview. */
                GL11.glCullFace(GL11.GL_BACK);
                GlStateManager._enableCull();
            }

            this.renderModel(framebuffer.getMainTexture(), format, pipeline, context.stack, context.overlay,
                context.isPicking() ? context.getPickingIndex() : context.light, context.color, context.ui, context.isPicking());
        }
        finally
        {
            GL11.glCullFace(cullFace);

            if (!culling)
            {
                GlStateManager._disableCull();
            }
        }
    }

    private void renderModel(Texture texture, VertexFormat format, RenderPipeline pipeline, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
    {
        float w = texture.width;
        float h = texture.height;

        /* TL = top left, BR = bottom right*/
        Vector4f crop = new Vector4f(0, 0, 0, 0);
        float uvTLx = crop.x / w;
        float uvTLy = crop.y / h;
        float uvBRx = 1 - crop.z / w;
        float uvBRy = 1 - crop.w / h;

        uvQuad.p1.set(uvTLx, uvTLy, 0);
        uvQuad.p2.set(uvBRx, uvTLy, 0);
        uvQuad.p3.set(uvTLx, uvBRy, 0);
        uvQuad.p4.set(uvBRx, uvBRy, 0);

        /* Calculate quad's size (vertices, not UV) */
        float scale = this.form.scale.get() * 2F;
        float ratioX = (w > h ? h / w : 1F) * scale;
        float ratioY = (h > w ? w / h : 1F) * scale;
        float TLx = (uvTLx - 0.5F) * ratioY;
        float TLy = -(uvTLy - 0.5F) * ratioX;
        float BRx = (uvBRx - 0.5F) * ratioY;
        float BRy = -(uvBRy - 0.5F) * ratioX;

        quad.p1.set(TLx, TLy, 0);
        quad.p2.set(BRx, TLy, 0);
        quad.p3.set(TLx, BRy, 0);
        quad.p4.set(BRx, BRy, 0);

        this.renderQuad(format, texture, pipeline, matrices, overlay, light, overlayColor, ui, picking);
    }

    private void renderQuad(VertexFormat format, Texture texture, RenderPipeline pipeline, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
    {
        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), matrices, picking);
        Color color = Color.white();

        color.mul(overlayColor);

        /* Everything the draw reads is copied: the quads are shared by every form and the stack belongs to the
         * caller, while a deferred draw is replayed later. */
        MatrixStack drawStack = new MatrixStack();
        float[] quadXY = {quad.p1.x, quad.p1.y, quad.p2.x, quad.p2.y, quad.p3.x, quad.p3.y, quad.p4.x, quad.p4.y};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};

        drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
        drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(color.a, this.form.noshadingOpacity.get(), ui, picking, false, false, () -> this.faceDistanceSq(drawStack, quadXY),
            () -> this.drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, texture, BBSShaders.modelPipeline, drawStack, color, quadXY, uvXY, overlay, light)))
        {
            return;
        }

        Runnable draw = () -> this.drawQuad(format, texture, pipeline, drawStack, color, quadXY, uvXY, overlay, light);

        /* A soft quad is drawn later, back to front, sorted by where the camera looks at its face; it does not write depth. */
        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> this.faceDistanceSq(drawStack, quadXY), draw))
        {
            draw.run();
        }
    }


    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private double faceDistanceSq(MatrixStack drawStack, float[] quadXY)
    {
        Matrix4f eye = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(drawStack.peek().getPositionMatrix());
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

    private void drawQuad(VertexFormat format, Texture texture, RenderPipeline pipeline, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);
        ModelOutlineRenderer.get().captureLayer(() -> this.buildQuad(format, matrices, color, quadXY, uvXY, overlay, light));
        ImmediateDraw.draw(this.buildQuad(format, matrices, color, quadXY, uvXY, overlay, light), pipeline);
    }

    private BuiltBuffer buildQuad(VertexFormat format, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry = matrices.peek();

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, format);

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

        return builder.end();
    }

    private VertexConsumer fill(VertexFormat format, VertexConsumer consumer, Matrix4f matrix, float x, float y, Color color, float u, float v, int overlay, int light, MatrixStack.Entry entry, float nz)
    {
        if (format == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).light(light).color(color.r, color.g, color.b, color.a);
        }

        if (format == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            return consumer.vertex(matrix, x, y, 0F).texture(u, v).color(color.r, color.g, color.b, color.a);
        }

        return consumer.vertex(matrix, x, y, 0F).color(color.r, color.g, color.b, color.a).texture(u, v).overlay(overlay).light(light).normal(entry, 0F, 0F, nz);
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        stack.push();
        this.applyTransforms(stack, true, transition);
        Matrix4f origin = new Matrix4f(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        matrices.put(prefix, new Matrix4f(stack.peek().getPositionMatrix()), origin);

        float width = MathUtils.clamp(this.form.width.get(), 2, 4096);
        float height = MathUtils.clamp(this.form.height.get(), 2, 4096);
        float scale = this.form.scale.get();

        Matrix4f parent = new Matrix4f(stack.peek().getPositionMatrix());
        MatrixStack childStack = new MatrixStack();
        MatrixCache children = new MatrixCache();

        /* The body parts live in the framebuffer's ortho box (-1..1 across the whole texture),
         * and the quad that shows it is that box times the scale and the aspect ratio. */
        float scaleX = scale * (height > width ? width / height : 1F);
        float scaleY = scale * (width > height ? height / width : 1F);

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                childStack.push();
                MatrixStackUtils.applyTransform(childStack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(entity, childStack, children, StringUtils.combinePaths(prefix, part.getId()), transition);

                childStack.pop();
            }
        }

        stack.pop();

        for (Map.Entry<String, MatrixCacheEntry> entry : children.entrySet())
        {
            MatrixCacheEntry child = entry.getValue();

            if (child.matrix() == null) continue;
            Matrix4f mapped = this.projectOrigin(parent, child.matrix(), scaleX, scaleY);
            Matrix4f originMapped = this.projectOrigin(parent, child.origin(), scaleX, scaleY);
            if (child.evaluatedRotation() != null)
            {
                matrices.put(entry.getKey(), mapped, originMapped, child.evaluatedRotation());
            }
            else
            {
                matrices.put(entry.getKey(), mapped, originMapped);
            }
        }
    }

    private Matrix4f projectOrigin(Matrix4f parent, Matrix4f child, float scaleX, float scaleY)
    {
        if (child == null)
        {
            return null;
        }

        /* Flatten positions only: gizmo orientation and rotation sampling need a full basis. */
        Matrix4f projected = new Matrix4f(child).setTranslation(child.m30() * scaleX, child.m31() * scaleY, 0F);

        return new Matrix4f(parent).mul(projected);
    }
}
