package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.cubic.render.vao.DeformedVaos;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ExtrudedForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.forms.renderers.utils.VaoPass;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.DrawState;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public class ExtrudedFormRenderer extends FormRenderer<ExtrudedForm>
{
    /** Around what was drawn last, in the space of the root of the form. */
    private ColorBounds drawn = VanillaFormColorPass.CUBE;

    /** @return the image as the geometry modifiers leave it. It is asked for in each draw: one that waited in a queue finds its own, or makes it again */
    private static ModelVAO shown(ModelVAO data, BoneDeform deform)
    {
        return DeformedVaos.of(data, PieceReach.FORM, deform, null);
    }

    public ExtrudedFormRenderer(ExtrudedForm form)
    {
        super(form);
    }

    @Override
    public void renderInUI(UIContext context, int x1, int y1, int x2, int y2)
    {
        PoseStack stack = GuiMatrices.space(context.batcher.getContext());

        stack.pushPose();

        Matrix4f uiMatrix = ModelFormRenderer.getUIMatrix(context, x1, y1, x2, y2);

        this.applyTransforms(uiMatrix, context.getTransition());
        MatrixStackUtils.multiply(stack, uiMatrix);
        stack.translate(0F, 1F, 0F);
        stack.scale(1.5F, 1.5F, 4F);
        stack.scale(this.form.uiScale.get(), this.form.uiScale.get(), this.form.uiScale.get());

        /* Shading fix */
        stack.last().normal().getScale(Vectors.EMPTY_3F);
        stack.last().normal().scale(1F / Vectors.EMPTY_3F.x, -1F / Vectors.EMPTY_3F.y, 1F / Vectors.EMPTY_3F.z);

        /* The matrix of the card mirrors Y, which turns the winding of the faces: with the culling some versions of the game leave on, only the back ones showed */
        boolean cull = DrawState.isCull();

        GlState.disableCull();
        DepthConvention.depthCloserOrEqual();

        try
        {
            this.renderModel(BBSPrograms::getModel,
                stack,
                OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, Colors.WHITE,
                context.getTransition(), true, false, () -> MatrixStackUtils.billboard(stack)
            );
        }
        finally
        {
            GlState.depthFunc(GL11.GL_ALWAYS);

            if (cull)
            {
                GlState.enableCull();
            }
        }

        stack.popPose();
    }

    @Override
    protected boolean facesCamera()
    {
        return this.form.billboard.get();
    }

    @Override
    public int faceCount()
    {
        ModelVAO data = BBSModClient.getTextures().getExtruder().get(this.form.texture.get());

        return data == null ? 0 : data.getVertexCount() / 6;
    }

    @Override
    public int averageColor()
    {
        return AverageColors.texture(this.form.texture.get(), this.form.color.get());
    }

    @Override
    protected void measureShape(String bone, Matrix4f root, List<GeometryPiece.Part> out)
    {
        DrawnParts.add(out, bone, this.drawn, root);
    }

    @Override
    protected void render3D(FormRenderingContext context)
    {
        boolean shading = this.form.shading.get();
        Supplier<GpuProgram> shader = this.getShader(context, VaoPass.getProgram(context, shading), VaoPass.getPicker(shading));

        this.renderModel(shader, context.stack, context.overlay, context.light, context.color, context.getTransition(), isInterface(context), context.stencilMap != null, context::faceCamera);
    }

    @Override
    protected void renderHidden(FormRenderingContext context)
    {
        if (this.form.billboard.get() && BBSModClient.getTextures().getExtruder().get(this.form.texture.get()) != null)
        {
            context.faceCamera();
        }
    }

    /** @param face turns the stack to the camera */
    private void renderModel(Supplier<GpuProgram> shader, PoseStack matrices, int overlay, int light, int overlayColor, float transition, boolean ui, boolean picking, Runnable face)
    {
        Link texture = this.form.texture.get();
        ModelVAO data = BBSModClient.getTextures().getExtruder().get(texture);

        if (data != null)
        {
            if (this.form.billboard.get())
            {
                face.run();
            }

            Color color = Colors.COLOR.set(overlayColor, true);
            Color formColor = this.form.color.get();
            float r = color.r * formColor.r;
            float g = color.g * formColor.g;
            float b = color.b * formColor.b;
            float a = color.a * formColor.a;

            /* The colour modifiers: the opacity goes to the colour, the effects are drawn as passes of the form */
            ColorPassPlan wholePlan = picking ? ColorPassPlan.EMPTY : VanillaFormColorPass.wholePlanOf(this.form);
            /* The body takes the effects that reach the render layer 0; the outline takes the ones that reach it (see ShellGroupPasses) */
            ColorPassPlan formPlan = ColorElementPlans.bodyOf(wholePlan);
            float formOpacity = a;

            a = formPlan.alphaOfForm(a);

            ColorBounds bounds = VanillaFormColorPass.CUBE;
            /* The effects go through the program of the pack too (the entity one the geometry is drawn with, which the pack patched), as the model form does; the luminous paints, which the
             * pack would light again, are queued for after the frame when the setting lets the form draw there */
            ColorPassPlan all = VanillaFormColorPass.layerEffectsOf(formPlan, bounds);
            ColorPassPlan plan = all;
            Color tint = new Color().set(r, g, b, a);
            GlintTable glint = picking ? null : GlintModifierPlans.bodyTableOf(this.form);
            GlintTable shellGlint = picking ? null : GlintModifierPlans.tableOf(this.form);
            float opacity = a;

            BBSModClient.getTextures().bindTexture(texture);

            /* The stack is copied so a soft draw, replayed later, does not see what the caller does to it. */
            PoseStack drawStack = SoftFlatDraw.copyOf(matrices);

            /* The Outline (Geometry): the silhouette of the image (not each step of the pixels), as the one of a billboard, in the middle plane of the extrusion */
            Texture image = BBSModClient.getTextures().getTexture(texture);
            float[] quadXY = this.imageQuad(image);

            this.drawn = VanillaFormColorPass.quadBounds(quadXY);

            float[] uvXY = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};
            GeometryStream stream = FormUtilsClient.getProvider().getStream();
            BoneDeform deform = stream == null ? null : stream.within(drawStack.last().pose());
            VaoPass vao = new VaoPass(() -> shown(data, deform), drawStack, overlay, this.form.pbrNormalIntensity.get(), this.form.pbrSpecularIntensity.get());
            FlatMesh surface = FlatMesh.ofForm(drawStack, quadXY, uvXY, null);

            /* The contour of an Outline (Visual): the silhouette of the image in the middle plane, as the outline (Geometry) takes it, and the shells of that outline */
            if (!picking && image != null)
            {
                Color silhouette = new Color().set(1F, 1F, 1F, opacity);

                OutlineFlatContour.capture(drawStack, surface, silhouette, image.id);
                OutlineFlatContour.captureShells(this.form, drawStack, surface, image, true);
            }

            /* The shells that are faint or translucent go to a queue of their own (see FlatShellRoutes): the draw of the form leaves them out */
            Set<FlatShellRoutes.Key> routed = FlatShellRoutes.route(this.form, wholePlan, formOpacity, opacity, shellGlint, ui, picking, () -> SoftFlatDraw.eyeDistanceSq(drawStack),
                (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, surface, image, true, light, pass.opacity(), ui || picking),
                (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, surface, image, true, pass.opacity(), light, ui || picking));

            Runnable draw = () ->
            {
                ShellGroupPasses.each(this.form, wholePlan, formOpacity, opacity, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, surface, image, true, light, pass.opacity(), ui || picking)));
                if (!SoftFlatDraw.hiddenBody(tint.a, ui, picking))
                {
                    vao.effects(plan, bounds, shader, tint, light);
                    vao.glint(glint, opacity, BBSModClient.getTextures().getTexture(texture).id, light);
                }
                ShellGroupPasses.each(this.form, wholePlan, formOpacity, opacity, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.glint(pass.glint(), this.form, drawStack, surface, image, true, pass.opacity(), light, ui || picking)));
            };

            /* With No shading it is drawn after the shader pack composed the frame, with the BBS model shader. */
            if (SoftFlatDraw.tryDeferPostComposite(a, this.form.noshadingOpacity.get(), ui, picking, true, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack),
                () ->
                {
                    ShellGroupPasses.each(this.form, wholePlan, formOpacity, opacity, shellGlint, FlatShellRoutes.unrouted(routed, (pass) -> OutlineFlatPass.draw(this.form, pass.plan(), drawStack, surface, image, true, light, pass.opacity(), ui || picking)));

                    /* After the frame there is nothing of the pack to follow: the programs of the mod, with every effect */
                    VanillaFormColorPass.forcingNativePrograms(() -> vao.effects(all, bounds, BBSPrograms::getModel, tint, light));
                }))
            {
                return;
            }

            /* A soft extruded form is drawn later, back to front, like any other soft form. */
            if (!SoftFlatDraw.tryDefer(a, ui, picking, true, () -> SoftFlatDraw.eyeDistanceSq(drawStack), draw))
            {
                draw.run();
            }
            else if (BBSRendering.useIrisWorldEntityShader(true))
            {
            /* What is drawn after the pack composed the frame (the glint of a label) tests the depth of the scene, which a soft form did not write: the depth of the face and of its outline goes in
             * first, so what stands behind them is hidden (the colors are not touched) */
                SoftFlatDraw.deferPostComposite(ui, picking, true, () -> 1.0E30D, () -> VanillaFormColorPass.forcingNativePrograms(() ->
                {
                    GlState.colorMask(false, false, false, false);
                    GlState.writeDepth(true);

                    try
                    {
                        OutlineFlatPass.drawDepth(this.form, drawStack, surface, image, true, light, opacity, ui || picking);
                        vao.effects(ColorPassPlan.EMPTY, bounds, BBSPrograms::getModel, tint, light);
                    }
                    finally
                    {
                        GlState.colorMask(true, true, true, true);
                        GlState.depthMask(false);
                    }
                }));
            }
        }
    }

    /**
     * The corners of the image as the extrusion places them (top left, top right, bottom left, bottom right, x then y): centered, the long side one block
     * (see {@code TextureExtruder}); the image runs from 0 at the top to 1 at the bottom, as in a billboard.
     */
    private float[] imageQuad(Texture image)
    {
        float px = 0.5F;
        float py = 0.5F;

        if (image != null && image.width > image.height)
        {
            py = image.height / (float) image.width * 0.5F;
        }
        else if (image != null && image.height > image.width)
        {
            px = image.width / (float) image.height * 0.5F;
        }

        return new float[] {-px, py, px, py, -px, -py, px, -py};
    }
}
