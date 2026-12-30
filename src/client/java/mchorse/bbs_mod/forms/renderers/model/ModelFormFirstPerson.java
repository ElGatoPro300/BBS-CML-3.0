package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.effects.material.render.MaterialModifierPlans;
import mchorse.bbs_mod.effects.pbr.render.FormPbrBinder;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.util.math.RotationAxis;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Both hands of a model with an animation controller, posed by the layers it has for the first person. */
public final class ModelFormFirstPerson
{
    /** Where the eyes are over the feet of the model, in blocks of the model. */
    private static final float EYES = 27.6F / 16F;

    private final ModelFormWorldDraw.Host host;

    public ModelFormFirstPerson(ModelFormWorldDraw.Host host)
    {
        this.host = host;
    }

    /**
     * @param context its stack is at the eyes and looks along the view
     * @param arms the bones that are drawn besides what they hold
     * @param bobbing whether the stack already moves with the steps
     * @param matrices where the drawn bones are kept, or {@code null}
     *
     * @return whether the model drew its hands
     */
    public boolean render(FormRenderingContext context, Predicate<String> arms, boolean bobbing, MatrixCache matrices)
    {
        this.host.ensureAnimator(context.getTransition());

        ModelInstance model = this.host.getModel();

        if (model == null || !(this.host.getAnimator() instanceof Animator animator))
        {
            return false;
        }

        ModelForm form = this.host.getForm();
        Color color = form.color.get().copy();

        /* The arms of the first person have no smear: it would go through the camera */
        this.host.getDrawPipeline().getGeometry().clear();
        model.model.resetPose();

        Set<String> bones = animator.applyFirstPerson(context.entity, model, context.getTransition(), bobbing);

        if (bones == null)
        {
            return false;
        }

        bones.removeIf(arms.negate());
        model.model.applyPose(this.host.getPose());
        context.stack.push();

        try (ArmBoneVisibilityScope visibility = new ArmBoneVisibilityScope(model.getModel(), bones))
        {
            /* The pose is made in front of the back of the model: the camera looks the other way */
            context.stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
            context.stack.translate(0F, -EYES, 0F);
            visibility.mask();

            Link link = form.texture.get();

            FormPbrBinder.bindTexture(link == null ? model.texture : link, MaterialModifierPlans.tableOf(form), System.identityHashCode(form), "", null);

            Supplier<ShaderProgram> mainShader = BBSRendering.useIrisWorldEntityShader(model.isVAORendered())
                ? BBSShaders.vanilla(ShaderProgramKeys.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL)
                : BBSShaders::getModel;

            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            this.host.getDrawPipeline().renderModel(context.entity, this.host.resolveWorldShader(context, mainShader), context.stack, model, context.light,
                context.overlay, color, color.a, null, false, null, context.getTransition(), null);
            this.host.getDrawPipeline().renderFirstPersonItems(context.entity, context.stack, model, color, context.light, context.getTransition());

            for (String bone : bones)
            {
                this.host.renderArmParts(context, bone);
            }

            if (matrices != null)
            {
                this.host.collectDrawnMatrices(context, matrices);
            }
        }
        finally
        {
            context.stack.pop();
        }

        return true;
    }
}
