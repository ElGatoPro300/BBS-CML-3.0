package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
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

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Map;
import java.util.function.Supplier;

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
    private Matrix4f createFboToQuadLocalMatrix()
    {
        float w = MathUtils.clamp(this.form.width.get(), 2, 4096);
        float h = MathUtils.clamp(this.form.height.get(), 2, 4096);
        float scale = this.form.scale.get() * 2F;
        float ratioX = (w > h ? h / w : 1F) * scale;
        float ratioY = (h > w ? w / h : 1F) * scale;
        Matrix4f matrix = new Matrix4f();

        matrix.identity();
        matrix.scale(ratioY * 0.5F, ratioX * 0.5F, 0F);

        return matrix;
    }

    @Override
    public void collectMatrices(IEntity entity, MatrixStack stack, MatrixCache matrices, String prefix, float transition)
    {
        Matrix4f mm = new Matrix4f();
        Matrix4f oo = new Matrix4f();

        stack.push();
        this.applyTransforms(stack, true, transition);
        oo.set(stack.peek().getPositionMatrix());
        stack.pop();

        stack.push();
        this.applyTransforms(stack, false, transition);
        mm.set(stack.peek().getPositionMatrix());

        matrices.put(prefix, mm, oo);

        Matrix4f fboToQuad = this.createFboToQuadLocalMatrix();
        Matrix4f composer = new Matrix4f(mm).mul(fboToQuad);

        int i = 0;

        for (BodyPart part : this.form.parts.getAllTyped())
        {
            Form form = part.getForm();

            if (form != null)
            {
                MatrixCache childMatrices = new MatrixCache();
                MatrixStack fboStack = new MatrixStack();

                fboStack.push();
                MatrixStackUtils.applyTransform(fboStack, part.transform.get());

                FormUtilsClient.getRenderer(form).collectMatrices(entity, fboStack, childMatrices, "", transition);

                fboStack.pop();

                String partPrefix = StringUtils.combinePaths(prefix, String.valueOf(i));

                for (Map.Entry<String, MatrixCacheEntry> entry : childMatrices.entrySet())
                {
                    MatrixCacheEntry child = entry.getValue();
                    Matrix4f childM = child.matrix();

                    if (childM == null)
                    {
                        continue;
                    }

                    String childKey = entry.getKey();
                    String fullPath = childKey.isEmpty() ? partPrefix : StringUtils.combinePaths(partPrefix, childKey);
                    Matrix4f mappedM = new Matrix4f(composer).mul(childM);
                    Matrix4f childO = child.origin();
                    Matrix4f mappedO = childO != null ? new Matrix4f(composer).mul(childO) : mappedM;

                    if (child.evaluatedRotation() != null)
                    {
                        matrices.put(fullPath, mappedM, mappedO, child.evaluatedRotation());
                    }
                    else
                    {
                        matrices.put(fullPath, mappedM, mappedO);
                    }
                }
            }

            i += 1;
        }

        stack.pop();
    }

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
        VertexFormat format = shading ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_LIGHT_COLOR;
        Supplier<ShaderProgram> shader = shading ? GameRenderer::getRenderTypeEntityTranslucentProgram : GameRenderer::getPositionTexLightmapColorProgram;

        this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, context.color, context.ui, context.isPicking());
    }

    private void renderModel(Texture texture, VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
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
        private final Matrix4f modelViewMatrix;
        private final VertexSorter vertexSorter;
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
            this.modelViewMatrix = new Matrix4f(RenderSystem.getModelViewMatrix());
            this.vertexSorter = RenderSystem.getVertexSorting();
            this.cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

            GL30.glCullFace(GL30.GL_FRONT);
            RenderSystem.setShaderLights(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-1F, 1F, 1F, -1F, -500F, 500F), VertexSorter.BY_Z);
            RenderSystem.getModelViewStack().push();
            RenderSystem.getModelViewStack().peek().getPositionMatrix().identity();
            RenderSystem.getModelViewStack().peek().getNormalMatrix().identity();
            RenderSystem.applyModelViewMatrix();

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

            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.prevDraw);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.prevRead);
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
            /* UI previews can apply a matrix without leaving it on the global stack. */
            RenderSystem.getModelViewStack().peek().getPositionMatrix().set(this.modelViewMatrix);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.getModelViewStack().pop();
            RenderSystem.setProjectionMatrix(this.projectionMatrix, this.vertexSorter);
            GL11.glCullFace(this.cullFace);
        }
    }
}
