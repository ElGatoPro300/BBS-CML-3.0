package mchorse.bbs_mod.ui.film.replays.overlays;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

/**
 * Interactive 3D preview viewport for evaluating a cubic model {@link Animation}
 * on a cloned {@link ModelForm} without mutating the live actor or scene.
 */
public final class UIAnimationPreview extends UIFormRenderer
{
    private static final float DEFAULT_YAW = -32F;
    private static final float DEFAULT_PITCH = 16F;

    private ModelForm previewForm;

    public UIAnimationPreview()
    {
        super();

        this.grid = true;
        this.resetCamera();
    }

    public void setModelForm(ModelForm source)
    {
        Form clone = source == null ? null : FormUtils.copy(source);

        if (clone instanceof ModelForm modelForm)
        {
            modelForm.actions.get().actions.clear();
            modelForm.transform.set(new Transform());
            modelForm.transformOverlay.set(new Transform());
            modelForm.pose.set(new Pose());
            modelForm.poseOverlay.set(new Pose());
            modelForm.visible.set(true);

            this.previewForm = modelForm;
            this.form = modelForm;
        }
        else
        {
            this.previewForm = null;
            this.form = null;
        }
    }

    public void applyAnimationTick(String animationKey, float tick)
    {
        if (this.previewForm == null)
        {
            return;
        }

        ModelInstance model = ModelFormRenderer.getModel(this.previewForm);
        Animation animation = model == null || animationKey == null ? null : model.animations.get(animationKey);

        if (animation != null)
        {
            model.model.resetPose();
            model.model.apply(this.entity, animation, tick, 1F, 0F, false);

            Pose sampled = model.model.createPose();

            model.model.resetPose();
            this.previewForm.pose.set(sampled);
        }
        else
        {
            this.previewForm.pose.set(new Pose());
        }
    }

    public void resetCamera()
    {
        this.setRotation(DEFAULT_YAW, DEFAULT_PITCH);
        this.setPosition(0F, 0.9F, 0F);
        this.setDistance(24);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        if (this.previewForm != null)
        {
            super.render(context);
        }
        else
        {
            String empty = UIKeys.OVERLAYS_POSES_PREVIEW_UNAVAILABLE.get();
            int w = context.batcher.getFont().getWidth(empty);
            int h = context.batcher.getFont().getHeight();

            context.batcher.textShadow(empty, this.area.mx() - w / 2, this.area.my() - h / 2, Colors.LIGHTEST_GRAY);
        }

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
    }
}
