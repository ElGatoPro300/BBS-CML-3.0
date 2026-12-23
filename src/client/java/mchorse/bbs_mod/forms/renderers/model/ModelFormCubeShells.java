package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.effects.color.render.ColorElementPlans;
import mchorse.bbs_mod.effects.glint.render.GlintElementViews;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGeometryRenderer;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.rendering.soft.SoftClass;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * The outlines (Geometry) of a model form that go around every cube and not around the form only: the body does not paint over
 * them, so they are drawn after it, with their glow and their glint, and the depth decides what is seen.
 */
final class ModelFormCubeShells
{
    private ModelFormCubeShells()
    {}

    /**
     * @return whether the form can show them: its body is drawn now and is opaque (it needs the depth of the body), and no color effect
     *         redraws the outline together with the body. Otherwise the outline goes around the form.
     */
    static boolean supports(ModelInstance model, ColorPassPlan colorPlan, float shellAlpha, float bodyAlpha)
    {
        return !SoftReplay.isReplaying()
            && SoftOpacityPolicy.classify(shellAlpha) == SoftClass.OPAQUE
            && SoftOpacityPolicy.classify(bodyAlpha) == SoftClass.OPAQUE
            && colorPlan.steps().stream().allMatch(ModelFormShellPass::isWholeGlow)
            && !ModelFormShellPass.translucentBones(model);
    }

    /** @param silhouette makes the silhouette of the body, which is asked only while the inner lines fade */
    static void draw(ModelInstance model, MatrixStack stack, OutlineGeometryTable cubes, ColorElementPlans elements, Supplier<ShaderProgram> program, float opacity, int light, Link texture, int modelTexture, GlintTable glint, IntSupplier silhouette)
    {
        int mask = OutlineGeometryRenderer.drawOverBody(model, stack, cubes, opacity, light, texture, silhouette);

        OutlineGeometryRenderer.glow(model, stack, cubes, opacity, texture, program, mask);

        if (glint == null)
        {
            return;
        }

        Runnable draw = () -> GlintModelPass.withBodyMask(mask, () -> GlintModelPass.beforeBody(() -> GlintElementViews.of(glint, cubes).eachShellGroup((view, layers, membership) ->
            GlintModelPass.render(view, FlatShellRoutes.shellGlint(elements.opacityOf(membership, opacity)), GlintFamily.ENTITY, model.model, stack, modelTexture, light, (selected, tint, illumination) ->
                OutlineGeometryRenderer.redraw(model, stack, cubes, selected, tint, illumination, texture, OutlineGeometryRenderer.Redraw.PLAIN, layers, mask)))));

        if (model.model instanceof BOBJModel)
        {
            GlintModelPass.supportingFormUv(() -> GlintModelPass.withModelMask(draw));
        }
        else
        {
            GlintModelPass.mirroringFormUv(draw);
        }
    }
}
