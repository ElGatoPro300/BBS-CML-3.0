package mchorse.bbs_mod.forms.renderers;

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
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Map;

public class FramebufferFormRenderer extends FormRenderer<FramebufferForm>
{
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

            context.batcher.icon(Icons.PLAYER, Colors.WHITE, (x1 + x2 - size) / 2F, (y1 + y2 - size) / 2F, size, size);
        }
        else
        {
            MatrixStack stack = context.batcher.getContext().getMatrices();
            Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

            RenderSystem.depthFunc(GL11.GL_LEQUAL);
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
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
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
        try (OffscreenScope scope = new OffscreenScope(context, framebuffer))
        {
            BBSRendering.renderOffscreen(() -> ModelOutlineRenderer.get().renderTarget(() -> super.renderBodyParts(context)));
        }

        boolean shading = !context.isPicking();
        VertexFormat format = shading ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_COLOR;
        ShaderProgramKey shader = this.getShader(context,
            shading ? ShaderProgramKeys.RENDERTYPE_ENTITY_TRANSLUCENT : ShaderProgramKeys.POSITION_TEX_COLOR,
            shading ? BBSShaders.PICKER_BILLBOARD_KEY : BBSShaders.PICKER_BILLBOARD_NO_SHADING_KEY
        );

        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        try
        {
            if (context.ui)
            {
                /* The two coincident faces have opposite normals; only the visible face may shade the preview. */
                GL11.glCullFace(GL11.GL_BACK);
                RenderSystem.enableCull();
            }

            this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, context.color, context.ui, context.isPicking());
        }
        finally
        {
            GL11.glCullFace(cullFace);

            if (!culling)
            {
                RenderSystem.disableCull();
            }
        }
    }

    private void renderModel(Texture texture, VertexFormat format, ShaderProgramKey shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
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
            format, texture, shader, matrices, color, quadXY, uvXY, overlay, light,
            ui, picking, this.form.noshadingOpacity.get(),
            false, false, false,
            true, colors
        ));
    }

    /** Lightweight GL/RenderSystem scope for rendering body parts into an offscreen FBO. */
    private static final class OffscreenScope implements AutoCloseable
    {
        private final FormRenderingContext context;
        private final int prevLight;
        private final int viewportX;
        private final int viewportY;
        private final int viewportW;
        private final int viewportH;
        private final int prevDraw;
        private final int prevRead;
        private final boolean scissorEnabled;
        private final int[] scissorBox = new int[4];
        private final float[] clearColor = new float[4];
        private final Vector3f light0;
        private final Vector3f light1;
        private final Matrix4f projectionMatrix;
        private final ProjectionType projectionType;
        private final int cullFace;

        private OffscreenScope(FormRenderingContext context, Framebuffer framebuffer)
        {
            this.context = context;
            this.prevLight = context.light;

            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer viewport = stack.mallocInt(4);

                GL30.glGetIntegerv(GL30.GL_VIEWPORT, viewport);

                this.viewportX = viewport.get(0);
                this.viewportY = viewport.get(1);
                this.viewportW = viewport.get(2);
                this.viewportH = viewport.get(3);
            }

            this.prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            this.prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            this.scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, this.scissorBox);
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);

            this.light0 = RenderSystem.shaderLightDirections[0];
            this.light1 = RenderSystem.shaderLightDirections[1];
            this.projectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
            this.projectionType = RenderSystem.getProjectionType();
            this.cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

            GL30.glCullFace(GL30.GL_FRONT);
            RenderSystem.setShaderLights(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-1F, 1F, 1F, -1F, -500F, 500F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().identity();

            framebuffer.apply();
            RenderSystem.disableScissor();
            RenderSystem.clearColor(0F, 0F, 0F, 0F);
            framebuffer.clear();

            context.stack.push();
            context.stack.peek().getPositionMatrix().identity();
            context.stack.peek().getNormalMatrix().identity();
            context.light = LightmapTextureManager.MAX_LIGHT_COORDINATE;

            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glEnable(GL11.GL_BLEND);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableBlend();
        }

        @Override
        public void close()
        {
            RenderSystem.clearColor(this.clearColor[0], this.clearColor[1], this.clearColor[2], this.clearColor[3]);
            this.context.light = this.prevLight;
            this.context.stack.pop();

            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.prevDraw);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.prevRead);
            RenderSystem.viewport(this.viewportX, this.viewportY, this.viewportW, this.viewportH);

            if (this.scissorEnabled)
            {
                RenderSystem.enableScissor(this.scissorBox[0], this.scissorBox[1], this.scissorBox[2], this.scissorBox[3]);
            }
            else
            {
                RenderSystem.disableScissor();
            }

            RenderSystem.setShaderLights(this.light0, this.light1);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.setProjectionMatrix(this.projectionMatrix, this.projectionType);
            GL11.glCullFace(this.cullFace);
        }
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
