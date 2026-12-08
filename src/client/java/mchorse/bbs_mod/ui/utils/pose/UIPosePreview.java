package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;

/**
 * Interactive 3D preview viewport for saved poses, cloning the active posed form
 * so browsing presets never mutates the user's live model or mob.
 */
public final class UIPosePreview extends UIFormRenderer
{
    private static final float DEFAULT_YAW = -30F;
    private static final float DEFAULT_PITCH = 14F;

    private boolean hasPreview;

    public UIPosePreview()
    {
        super();

        this.grid = true;
        this.resetCamera();
    }

    public void setTemplateForm(Form template)
    {
        Form clone = template == null ? null : FormUtils.copy(template);

        if (clone instanceof IPosedForm)
        {
            if (clone instanceof ModelForm modelForm)
            {
                modelForm.actions.get().actions.clear();
            }
            else if (clone instanceof MobForm mobForm)
            {
                mobForm.mobAnimationEnabled.set(false);
            }

            this.form = clone;
            this.hasPreview = true;
        }
        else
        {
            this.form = null;
            this.hasPreview = false;
        }
    }

    public void setPoseData(MapType poseData)
    {
        if (!this.hasPreview || !(this.form instanceof IPosedForm posed))
        {
            return;
        }

        Pose pose = new Pose();

        if (poseData != null)
        {
            pose.fromData(poseData);
        }

        posed.getPose().set(pose);
        posed.getPoseOverlay().set(new Pose());
    }

    public void resetCamera()
    {
        this.setRotation(DEFAULT_YAW, DEFAULT_PITCH);
        this.setPosition(0F, 1F, 0F);
        this.setDistance(22);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        if (this.hasPreview && this.form != null)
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
