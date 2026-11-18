package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.forms.BillboardForm;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Quad;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL13;

import java.util.Set;
import java.util.function.Supplier;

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
        MatrixStack stack = context.batcher.getContext().getMatrices();

        stack.push();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 1.5F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        VertexFormat format = VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;

        this.renderModel(format, GameRenderer::getRenderTypeEntityTranslucentProgram,
            stack,
            OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, Colors.WHITE,
            context.getTransition(), true, false
        );

        stack.pop();
    }

    @Override
    public void render3D(FormRenderingContext context)
    {
        boolean shading = this.form.shading.get();

        if (BBSRendering.isIrisWorldShadersEnabled())
        {
            shading = true;
        }

        VertexFormat format = shading ? VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL : VertexFormats.POSITION_TEXTURE_COLOR;
        Supplier<ShaderProgram> shader = this.getShader(context,
            shading ? GameRenderer::getRenderTypeEntityTranslucentProgram : GameRenderer::getPositionTexColorProgram,
            shading ? BBSShaders::getPickerBillboardProgram : BBSShaders::getPickerBillboardNoShadingProgram
        );

        this.renderModel(format, shader, context.stack, context.overlay, context.light, context.color, context.getTransition(), context.ui, context.stencilMap != null);
    }

    private void renderModel(VertexFormat format, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking)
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

        this.renderQuad(format, texture, shader, matrices, overlay, light, overlayColor, ui, picking);
    }

    /** Whether the image never changes, so the field of its silhouette for the outline is kept (a video overrides it: its frames change). */
    protected boolean isStill()
    {
        return true;
    }

    protected Texture getTexture(float transition)
    {
        Link link = this.form.texture.get();

        return link == null ? null : BBSModClient.getTextures().getTexture(link);
    }

    private void renderQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, int overlay, int light, int overlayColor, boolean ui, boolean picking)
    {
        Color color = this.form.color.get().copy();

        color.mul(overlayColor);

        if (this.form.billboard.get())
        {
            MatrixStackUtils.billboard(matrices);
        }

        /* Everything the draw reads is copied: the quads are shared by every billboard and the stack belongs
         * to the caller, while a soft draw is replayed later. */
        MatrixStack drawStack = new MatrixStack();
        float[] quadXY = {quad.p1.x, quad.p1.y, quad.p2.x, quad.p2.y, quad.p3.x, quad.p3.y, quad.p4.x, quad.p4.y};
        float[] uvXY = {uvQuad.p1.x, uvQuad.p1.y, uvQuad.p2.x, uvQuad.p2.y, uvQuad.p3.x, uvQuad.p3.y, uvQuad.p4.x, uvQuad.p4.y};
        boolean linear = this.form.linear.get();
        boolean mipmap = this.form.mipmap.get();

        drawStack.peek().getPositionMatrix().set(matrices.peek().getPositionMatrix());
        drawStack.peek().getNormalMatrix().set(matrices.peek().getNormalMatrix());

        /* The silhouette of a group of forms is being made: the image goes into it as it is */
        if (picking && OutlineBodyMask.drawing())
        {
            OutlineFlatPass.drawIntoMask(drawStack, quadXY, uvXY, texture);
        }

        /* The colour modifiers: the opacity goes to the colour, the effects are drawn as passes of the quad */
        ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
        /* The body takes the effects that reach the render layer 0; the outline takes the ones that reach it (see ShellGroupPasses) */
        ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
        float formOpacity = color.a;

        color.a = formPlan.alphaOfForm(color.a);

        ColorBounds bounds = VanillaFormColorPass.quadBounds(quadXY);
        ColorPassPlan plan = VanillaFormColorPass.glowEffectsOf(formPlan, bounds);
        ColorPassPlan luminous = VanillaFormColorPass.luminousAfterPack(formPlan, bounds);
        GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
        GlintTable shellGlint = picking ? null : GlintModifierPlans.tableOf(this.form);

        /* The contour of an Outline (Visual): the quad and the shells of the Outline (Geometry), captured at once even if the colour draw is deferred */
        if (!picking)
        {
            ModelOutlineRenderer.get().captureLayer(() ->
            {
                RenderSystem.setShaderTexture(0, texture.id);

                return OutlineFlatContour.quad(drawStack, quadXY, uvXY, color);
            });
            OutlineFlatContour.captureShells(this.form, drawStack, quadXY, uvXY, texture, this.isStill());
        }

        /* The shells that are faint or translucent go to a queue of their own (see FlatShellRoutes): the draw of the form leaves them out */
        Set<FlatShellRoutes.Key> routed = FlatShellRoutes.route(this.form, wholePlan, formOpacity, color.a, shellGlint, ui, picking, () -> this.faceDistanceSq(drawStack, quadXY),
            (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, this.isStill(), light, pass.opacity(), ui || picking),
            (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, quadXY, uvXY, texture, this.isStill(), pass.opacity(), light, ui || picking));

        Runnable draw = () ->
        {
            /* The Outline (Geometry): before the body, in the same draw, so a soft queue replays it with the quad */
            ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, this.isStill(), light, pass.opacity(), ui || picking)));
            if (!SoftFlatDraw.hiddenBody(color.a, ui, picking))
            {
                this.drawEffects(plan, bounds, format, shader, texture, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap);
                this.drawGlint(glint, color.a, texture, drawStack, quadXY, uvXY, overlay, light);
            }
            ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, quadXY, uvXY, texture, this.isStill(), pass.opacity(), light, ui || picking)));
            this.deferLuminous(luminous, bounds, texture, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap, ui, picking);
        };

        /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader and no
         * depth test: a zero-thickness quad does not match the pack depth and would show stippled. */
        if (SoftFlatDraw.tryDeferPostComposite(color.a, this.form.noshadingOpacity.get(), ui, picking, false, false, () -> this.faceDistanceSq(drawStack, quadXY),
            () ->
            {
                ShellGroupPasses.each(this.form, wholePlan, formOpacity, color.a, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, quadXY, uvXY, texture, this.isStill(), light, pass.opacity(), ui || picking)));

                /* This draw is after the frame: it has nothing of the pack to follow, so its effects are the ones of the mod */
                VanillaFormColorPass.forcingNativePrograms(() -> this.drawEffects(formPlan.forLimb(null).visibleIn(bounds), bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap));
            }))
        {
            return;
        }

        /* A soft billboard is drawn later, back to front, sorted by where the camera looks at its face. It does
         * not write depth, so it never hides a soft form that is almost at the same distance. */
        if (!SoftFlatDraw.tryDefer(color.a, ui, picking, false, () -> this.faceDistanceSq(drawStack, quadXY), draw))
        {
            draw.run();
        }
        else if (BBSRendering.useIrisWorldEntityShader(true))
        {
            /* What is drawn after the pack composed the frame (the glint of a label) tests the depth of the scene, which a soft form did not write: the depth of the face goes in first, so
             * what stands behind it is hidden (the colors are not touched) */
            SoftFlatDraw.deferPostComposite(ui, picking, true, () -> 1.0E30D, () -> VanillaFormColorPass.forcingNativePrograms(() ->
            {
                RenderSystem.colorMask(false, false, false, false);
                RenderSystem.depthMask(true);

                try
                {
                    OutlineFlatPass.drawDepth(this.form, drawStack, quadXY, uvXY, texture, this.isStill(), light, color.a, ui || picking);
                    this.drawEffects(ColorPassPlan.EMPTY, bounds, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, color, quadXY, uvXY, overlay, light, linear, mipmap);
                }
                finally
                {
                    RenderSystem.colorMask(true, true, true, true);
                    RenderSystem.depthMask(false);
                }
            }));
        }
    }

    /**
     * The luminous paints of the form with a shader pack: flat color over the quad, drawn after the pack composed the frame with the programs of the
     * mod, with the depth of the scene (pulled a little toward the camera: a quad has no thickness to match the depth the pack left).
     */
    private void deferLuminous(ColorPassPlan luminous, ColorBounds bounds, Texture texture, MatrixStack drawStack, Color color, float[] quadXY, float[] uvXY, int overlay, int light, boolean linear, boolean mipmap, boolean ui, boolean picking)
    {
        if (luminous.isEmpty() || ui || picking)
        {
            return;
        }

        SoftFlatDraw.deferPostComposite(ui, picking, true, () -> this.faceDistanceSq(drawStack, quadXY), () -> VanillaFormColorPass.forcingNativePrograms(() ->
        {
            RenderSystem.polygonOffset(-1F, -1F);
            RenderSystem.enablePolygonOffset();

            try
            {
                /* Only the paints: the quad itself was drawn by the pack */
                ModelSurfaceColorPass.renderAddedPasses(luminous, bounds, drawStack, VanillaFormColorPass.PLAIN, color,
                    this.quadDraw(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, BBSShaders::getModel, texture, drawStack, quadXY, uvXY, overlay, linear, mipmap));
            }
            finally
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
            }
        }));
    }

    /** The quad once per pass of the colour effects; with none it is the one draw there always was. */
    private void drawEffects(ColorPassPlan plan, ColorBounds bounds, VertexFormat format, Supplier<ShaderProgram> shader, Texture texture, MatrixStack drawStack, Color color, float[] quadXY, float[] uvXY, int overlay, int light, boolean linear, boolean mipmap)
    {
        VanillaFormColorPass.run(plan, bounds, drawStack, color, light, shader, this.quadDraw(format, shader, texture, drawStack, quadXY, uvXY, overlay, linear, mipmap));
    }

    /** The draw of the quad that the passes of the effects call: with the program the pass asks for, or the one of the form when it asks for none. */
    private ModelSurfaceColorPass.Draw quadDraw(VertexFormat format, Supplier<ShaderProgram> shader, Texture texture, MatrixStack drawStack, float[] quadXY, float[] uvXY, int overlay, boolean linear, boolean mipmap)
    {
        return (program, shade, illumination) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null)
            {
                this.drawQuad(format, texture, shader, drawStack, shade, quadXY, uvXY, overlay, illumination, linear, mipmap);
            }
            else
            {
                this.drawQuad(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, texture, () -> effect, drawStack, shade, quadXY, uvXY, overlay, illumination, linear, mipmap);
            }
        };
    }

    private static final int[] FRONT = {4, 2, 0, 4, 6, 2};
    private static final int[] BACK = {0, 2, 4, 2, 6, 4};

    /** The glint of the modifier over the image: the quad drawn again with the glint program, limited by the alpha of the image. */
    private void drawGlint(GlintTable glint, float opacity, Texture texture, MatrixStack drawStack, float[] quadXY, float[] uvXY, int overlay, int light)
    {
        GlintModelPass.supportingFormUv(() -> GlintModelPass.render(glint, opacity, GlintFamily.ENTITY, null, drawStack, texture.id, light, (program, tint, illumination) ->
            this.drawGlintQuad(program, drawStack, quadXY, uvXY, overlay, illumination)));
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

        /* The Form mapping under a shader pack: the position on the quad (the plane of the face) is the UV, two units per block */
        boolean formUv = GlintModelPass.isFormUv();

        for (int i : FRONT)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, formUv ? quadXY[i] * 2F : uvXY[i], formUv ? quadXY[i + 1] * 2F : uvXY[i + 1], overlay, light, entry, 1F);
        }

        for (int i : BACK)
        {
            this.fill(format, builder, matrix, quadXY[i], quadXY[i + 1], color, formUv ? quadXY[i] * 2F : uvXY[i], formUv ? quadXY[i + 1] * 2F : uvXY[i + 1], overlay, light, entry, -1F);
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

    private void drawQuad(VertexFormat format, Texture texture, Supplier<ShaderProgram> shader, MatrixStack matrices, Color color, float[] quadXY, float[] uvXY, int overlay, int light, boolean linear, boolean mipmap)
    {
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry = matrices.peek();
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        gameRenderer.getLightmapTextureManager().enable();
        gameRenderer.getOverlayTexture().setupOverlayColor();

        BBSModClient.getTextures().bindTexture(texture);
        RenderSystem.setShader(shader);

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(texture.id);
        texture.setFilterMipmap(linear, mipmap);
        /* A glow asks for a color brighter than a vertex holds: the quad is drawn once per unit of brightness, and the additive blend of the glow adds them */
        boolean glow = FlatQuadGlow.ownsBlend();
        boolean capture = FlatQuadGlow.isCapturing();
        float factor = glow ? FlatQuadGlow.factor(color) : 1F;
        int passes = glow && !capture ? FlatQuadGlow.passes(factor) : 1;

        /* Under a pack the brightness of a glow is the emission of the program (the pack blooms it in its color), when an adapter patched that program to take it:
         * then one draw with a color that fits, and the intensity as the boost; otherwise the passes above give the brightness to the color */
        ShaderProgram boostProgram = glow && !capture && VanillaFormColorPass.usesPack() ? shader.get() : null;
        boolean boosted = boostProgram != null && PackEmission.supports(boostProgram);

        if (boosted)
        {
            passes = 1;
        }

        /* The capture of a halo has no blend and writes the radiance as it is: the brightness goes in the color of the program, in one draw */
        float modulator = glow ? FlatQuadGlow.modulator(capture, boosted, factor) : 1F;

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        try (PackEmission boost = boosted ? new PackEmission(boostProgram, factor) : null)
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color shade = capture || boosted ? FlatQuadGlow.scaled(color, factor) : glow ? FlatQuadGlow.pass(color, factor, pass) : color;
                BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, format);

                /* Front */
                this.fill(format, builder, matrix, quadXY[4], quadXY[5], shade, uvXY[4], uvXY[5], overlay, light, entry, 1F);
                this.fill(format, builder, matrix, quadXY[2], quadXY[3], shade, uvXY[2], uvXY[3], overlay, light, entry, 1F);
                this.fill(format, builder, matrix, quadXY[0], quadXY[1], shade, uvXY[0], uvXY[1], overlay, light, entry, 1F);

                this.fill(format, builder, matrix, quadXY[4], quadXY[5], shade, uvXY[4], uvXY[5], overlay, light, entry, 1F);
                this.fill(format, builder, matrix, quadXY[6], quadXY[7], shade, uvXY[6], uvXY[7], overlay, light, entry, 1F);
                this.fill(format, builder, matrix, quadXY[2], quadXY[3], shade, uvXY[2], uvXY[3], overlay, light, entry, 1F);

                /* Back */
                this.fill(format, builder, matrix, quadXY[0], quadXY[1], shade, uvXY[0], uvXY[1], overlay, light, entry, -1F);
                this.fill(format, builder, matrix, quadXY[2], quadXY[3], shade, uvXY[2], uvXY[3], overlay, light, entry, -1F);
                this.fill(format, builder, matrix, quadXY[4], quadXY[5], shade, uvXY[4], uvXY[5], overlay, light, entry, -1F);

                this.fill(format, builder, matrix, quadXY[2], quadXY[3], shade, uvXY[2], uvXY[3], overlay, light, entry, -1F);
                this.fill(format, builder, matrix, quadXY[6], quadXY[7], shade, uvXY[6], uvXY[7], overlay, light, entry, -1F);
                this.fill(format, builder, matrix, quadXY[4], quadXY[5], shade, uvXY[4], uvXY[5], overlay, light, entry, -1F);

                if (!glow)
                {
                    RenderSystem.defaultBlendFunc();
                }

                if (!capture)
                {
                    RenderSystem.enableBlend();
                }

                BufferRenderer.drawWithGlobalProgram(builder.end());
            }
        }

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        texture.setFilterMipmap(false, false);

        gameRenderer.getLightmapTextureManager().disable();
        gameRenderer.getOverlayTexture().teardownOverlayColor();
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
