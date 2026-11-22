package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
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
import mchorse.bbs_mod.forms.renderers.utils.TexturedQuadPass;
import mchorse.bbs_mod.graphics.FormLighting;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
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
        float scale = this.form.scale.get() * 2F;
        float ratioX = (w > h ? h / w : 1F) * scale;
        float ratioY = (h > w ? w / h : 1F) * scale;
        float halfX = 0.5F * ratioY;
        float halfY = 0.5F * ratioX;

        float[] quadXY = {-halfX, halfY, halfX, halfY, -halfX, -halfY, halfX, -halfY};
        float[] uvXY = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};

        FormColorDraw colors = new FormColorDraw(this.form.colorEffects.get(), matrices, picking);
        Color color = Color.white();

        color.mul(overlayColor);

        TexturedQuadPass.submit(new TexturedQuadPass.Spec(
            format, texture, pipeline, matrices, color, quadXY, uvXY, overlay, light,
            ui, picking, this.form.noshadingOpacity.get(),
            false, false, false,
            true, colors
        ));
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
