package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.IPosedForm;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.presets.KeyframePresetPlayer;
import mchorse.bbs_mod.utils.presets.PresetInspection;

import net.minecraft.world.level.block.Blocks;

/**
 * Interactive 3D preview viewport for presets: renders looping keyframe/state
 * animations on a clone of the active form (or a reference block) and displays
 * body-part / gun forms directly.
 */
public final class UIPreset3DPreview extends UIFormRenderer
{
    private static final float DEFAULT_YAW = -32F;
    private static final float DEFAULT_PITCH = 16F;

    private final KeyframePresetPlayer.FrameState frameState = new KeyframePresetPlayer.FrameState();
    private boolean hasContent;

    public UIPreset3DPreview()
    {
        super();

        this.grid = true;
        this.resetCamera();
    }

    public void showAnimated(Form contextForm)
    {
        Form clone = contextForm == null ? null : FormUtils.copy(contextForm);

        if (clone == null)
        {
            BlockForm block = new BlockForm();

            block.blockState.set(Blocks.TARGET.defaultBlockState());
            clone = block;
        }
        else
        {
            if (clone instanceof ModelForm modelForm)
            {
                modelForm.actions.get().actions.clear();
            }
            else if (clone instanceof MobForm mobForm)
            {
                mobForm.mobAnimationEnabled.set(false);
            }
        }

        clone.transform.set(new Transform());
        clone.transformOverlay.set(new Transform());
        clone.visible.set(true);

        if (clone instanceof IPosedForm posed)
        {
            posed.getPose().set(new Pose());
            posed.getPoseOverlay().set(new Pose());
        }

        this.form = clone;
        this.hasContent = true;
    }

    public void showStaticPreset(PresetInspection.Kind kind, MapType data)
    {
        Form loaded = this.extractStaticForm(kind, data);

        if (loaded != null)
        {
            if (loaded instanceof ModelForm modelForm)
            {
                modelForm.actions.get().actions.clear();
            }

            this.form = loaded;
            this.hasContent = true;
            this.resetCamera();
        }
        else
        {
            this.form = null;
            this.hasContent = false;
        }
    }

    public void clearPreview()
    {
        this.form = null;
        this.hasContent = false;
    }

    public void applyFrame(KeyframePresetPlayer player, float localTick)
    {
        if (!this.hasContent || this.form == null || player == null)
        {
            return;
        }

        player.evaluate(localTick, this.frameState);

        if (this.frameState.hasTransform)
        {
            this.form.transform.set(this.frameState.transform.copy());
        }
        else
        {
            this.form.transform.set(new Transform());
        }

        this.form.visible.set(!this.frameState.hasVisible || this.frameState.visible);

        if (this.form instanceof IPosedForm posed)
        {
            if (this.frameState.hasPose)
            {
                posed.getPose().set(this.frameState.pose.copy());
            }
            else
            {
                posed.getPose().set(new Pose());
            }
        }

        if (this.frameState.hasColor)
        {
            if (this.form instanceof ModelForm modelForm)
            {
                modelForm.color.set(this.frameState.color.copy());
            }
            else if (this.form instanceof MobForm mobForm)
            {
                mobForm.color.set(this.frameState.color.copy());
            }
            else if (this.form instanceof BlockForm blockForm)
            {
                blockForm.color.set(this.frameState.color.copy());
            }
        }

        if (this.frameState.hasShapeKeys && this.form instanceof ModelForm modelForm)
        {
            modelForm.shapeKeys.get().shapeKeys.clear();
            modelForm.shapeKeys.get().shapeKeys.putAll(this.frameState.shapeKeys.shapeKeys);
        }
    }

    public void resetCamera()
    {
        this.setRotation(DEFAULT_YAW, DEFAULT_PITCH);
        this.setPosition(0F, 0.85F, 0F);
        this.setDistance(24);
    }

    @Override
    public void render(UIContext context)
    {
        this.area.render(context.batcher, 0xff0d1118);

        if (this.hasContent && this.form != null)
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

    private Form extractStaticForm(PresetInspection.Kind kind, MapType data)
    {
        if (data == null)
        {
            return null;
        }

        if (kind == PresetInspection.Kind.BODY_PART)
        {
            if (data.has("body_parts") && data.get("body_parts").isList())
            {
                ListType parts = data.getList("body_parts");

                if (!parts.isEmpty() && parts.getMap(0).get("form") instanceof MapType formMap)
                {
                    return FormUtils.fromData(formMap);
                }
            }
            else if (data.get("form") instanceof MapType formMap)
            {
                return FormUtils.fromData(formMap);
            }
        }
        else if (kind == PresetInspection.Kind.GUN)
        {
            for (String key : new String[] {"form", "projectile", "muzzle_flash", "shell"})
            {
                if (data.get(key) instanceof MapType formMap && !formMap.getString("id").isEmpty())
                {
                    return FormUtils.fromData(formMap);
                }
            }
        }

        return null;
    }
}
