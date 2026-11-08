package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.FramebufferForm;
import mchorse.bbs_mod.forms.forms.utils.FramebufferView;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCacheEntry;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.FramebufferPool;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.Map;
import java.util.function.Supplier;

public class FramebufferFormRenderer extends FormRenderer<FramebufferForm>
{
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
    private Matrix4f createFboToQuadLocalMatrix()
    {
        float unitX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get());
        float unitY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get());
        Matrix4f matrix = new Matrix4f();

        /* One unit of the buffer is one unit of the quad whatever the view extent: the extent only shows more of the canvas */
        matrix.identity();
        matrix.scale(unitX, unitY, 0F);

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
        Framebuffer framebuffer = pool.get(
            FramebufferView.edge(this.form.width.get(), this.form.viewExtentX.get()),
            FramebufferView.edge(this.form.height.get(), this.form.viewExtentY.get()));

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
        int x;
        int y;
        int width;
        int height;

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer viewport = stack.mallocInt(4);

            GL30.glGetIntegerv(GL30.GL_VIEWPORT, viewport);

            x = viewport.get(0);
            y = viewport.get(1);
            width = viewport.get(2);
            height = viewport.get(3);
        }

        int prevDraw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevRead = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        int[] scissorBox = new int[4];
        float[] clearColor = new float[4];

        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);

        Vector3f light0 = RenderSystem.shaderLightDirections[0];
        Vector3f light1 = RenderSystem.shaderLightDirections[1];
        Matrix4f projectionMatrix = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorter vertexSorter = RenderSystem.getVertexSorting();
        int cullFace = GL11.glGetInteger(GL11.GL_CULL_FACE_MODE);

        GL30.glCullFace(GL30.GL_FRONT);
        RenderSystem.setShaderLights(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
        float halfX = FramebufferView.extent(this.form.viewExtentX.get());
        float halfY = FramebufferView.extent(this.form.viewExtentY.get());

        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(-halfX, halfX, halfY, -halfY, -500F, 500F), VertexSorter.BY_Z);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();

        framebuffer.apply();
        RenderSystem.disableScissor();

        RenderSystem.clearColor(0F, 0F, 0F, 0F);
        framebuffer.clear();

        context.stack.push();
        context.stack.peek().getPositionMatrix().identity();
        context.stack.peek().getNormalMatrix().identity();

        int light = context.light;

        context.light = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GL11.glEnable(GL11.GL_BLEND);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();

        try
        {
            BBSRendering.renderOffscreen(() -> ModelOutlineRenderer.get().renderTarget(() -> super.renderBodyParts(context)));
        }
        finally
        {
            RenderSystem.clearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            context.light = light;
        }

        context.stack.pop();

        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);

        RenderSystem.viewport(x, y, width, height);

        if (scissorEnabled)
        {
            RenderSystem.enableScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        }
        else
        {
            RenderSystem.disableScissor();
        }

        RenderSystem.setShaderLights(light0, light1);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();

        RenderSystem.setProjectionMatrix(projectionMatrix, vertexSorter);
        GL11.glCullFace(cullFace);

        boolean shading = !context.isPicking();
        VertexFormat format = shading ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_COLOR;
        Supplier<ShaderProgram> shader = shading ? GameRenderer::getRenderTypeEntityTranslucentProgram : GameRenderer::getPositionTexColorProgram;

        this.renderModel(framebuffer.getMainTexture(), format, shader, context.stack, context.overlay, context.light, context.color, context.ui, context.isPicking());
    }

    private void renderModel(Texture texture, VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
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
        float sizeX = FramebufferView.unitX(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentX.get());
        float sizeY = FramebufferView.unitY(this.form.width.get(), this.form.height.get(), this.form.scale.get()) * 2F * FramebufferView.extent(this.form.viewExtentY.get());
        float TLx = (uvTLx - 0.5F) * sizeX;
        float TLy = -(uvTLy - 0.5F) * sizeY;
        float BRx = (uvBRx - 0.5F) * sizeX;
        float BRy = -(uvBRy - 0.5F) * sizeY;

        quad.p1.set(TLx, TLy, 0);
        quad.p2.set(BRx, TLy, 0);
        quad.p3.set(TLx, BRy, 0);
        quad.p4.set(BRx, BRy, 0);

        this.renderQuad(format, texture, shader, matrices, overlay, light, overlayColor, ui, picking);
    }

    private void renderQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
    {
        Color color = Color.white();

        color.mul(overlayColor);

        /* Everything the draw reads is copied: the quads are shared by every form and the stack belongs to the
         * caller, while a deferred draw is replayed later. */
        MatrixStack drawStack = new MatrixStack();
        float[] quadXY = {quad.p1.x, quad.p1.y, quad.p2.x, quad.p2.y, quad.p3.x, quad.p3.y, quad.p4.x, quad.p4.y};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};

        drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
        drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

        /* The colour modifiers act on the image of the framebuffer like on a billboard: the opacity goes to the
         * colour, the effects are drawn as passes of the quad */
        ColorPassPlan formPlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.planOf(this.form);

        color.a = formPlan.alphaOfForm(color.a);

        ColorBounds bounds = VanillaFormColorPass.quadBounds(quadXY);
        ColorPassPlan plan = VanillaFormColorPass.effectsOf(formPlan, bounds);
        GlintTable glint = picking ? null : GlintModifierPlans.tableOf(this.form);

        /* Capture while the parent's outline scope is active, even if the color draw is deferred. */
        ModelOutlineRenderer.get().captureLayer(() ->
        {
            RenderSystem.setShaderTexture(0, texture.id);

            return this.buildQuad(format, drawStack, color, quadXY, uvXY, overlay, light);
        });

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(color.a, this.form.noshadingOpacity.get(), ui, picking, false, false, () -> this.faceDistanceSq(drawStack, quadXY),
            () -> this.drawEffects(plan, bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, color, quadXY, uvXY, overlay, light)))
        {
            return;
        }

        Runnable draw = () ->
        {
            this.drawEffects(plan, bounds, format, shader, texture, drawStack, color, quadXY, uvXY, overlay, light);
            this.drawGlint(glint, color.a, texture, drawStack, quadXY, uvXY, overlay, light);
        };

        /* A soft quad is drawn later, back to front, sorted by where the camera looks at its face; it does not write depth. */
        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> this.faceDistanceSq(drawStack, quadXY), draw))
        {
            draw.run();
        }
    }

    /** The quad once per pass of the colour effects; with none it is the one draw there always was. */
    private void drawEffects(ColorPassPlan plan, ColorBounds bounds, VertexFormat format, Supplier<ShaderProgram> shader, Texture texture, MatrixStack drawStack, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        VanillaFormColorPass.run(plan, bounds, drawStack, color, light, (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                this.drawQuad(format, texture, shader, drawStack, shade, quadXY, uvXY, overlay, illumination);
            }
            else
            {
                this.drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, texture, () -> effect, drawStack, shade, quadXY, uvXY, overlay, illumination);
            }
        });
    }

    private static final int[] FRONT = {4, 2, 0, 4, 6, 2};
    private static final int[] BACK = {0, 2, 4, 2, 6, 4};

    /** The glint of the modifier over the image: the quad drawn again with the glint program, limited by the alpha of the image. */
    private void drawGlint(GlintTable glint, float opacity, Texture texture, MatrixStack drawStack, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, texture.id, light, (program, tint, illumination) ->
            this.drawGlintQuad(program, drawStack, quadXY, uvXY, overlay, illumination));
    }

    /** One glint pass: no texture of the form is bound and the blend is the one the glint pass set. */
    private void drawGlintQuad(Supplier<ShaderProgram> program, MatrixStack matrices, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry = matrices.peek();
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;
        Color color = Color.white();

        gameRenderer.getLightmapTextureManager().enable();
        RenderSystem.setShader(program);

        VertexFormat format = program.get().getFormat();
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, format);

        for (int i : FRONT)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, uvXY[i], uvXY[i + 1], overlay, light, entry, 1F);
        }

        for (int i : BACK)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, uvXY[i], uvXY[i + 1], overlay, light, entry, -1F);
        }

        BufferRenderer.drawWithGlobalProgram(builder.end());

        gameRenderer.getLightmapTextureManager().disable();
    }

    /** Sort key of the face: the point the look ray reaches, in eye space, pulled slightly toward the camera. */
    private double faceDistanceSq(MatrixStack drawStack, float[] quadXY)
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

    private void drawQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(texture.id);
        BBSModClient.getTextures().bindTexture(texture);
        RenderSystem.setShader(shader);

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableBlend();
        BufferRenderer.drawWithGlobalProgram(this.buildQuad(format, matrices, color, quadXY, uvXY, overlay, light));

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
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
}
