package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.film.replays.pov.PovHandTracks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.settings.values.core.ValuePose;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.IdentityHashMap;
import java.util.Map;

/** Applies authored POV values without changing a shared replay form's persistent or runtime state. */
final class PovArmFormScope implements AutoCloseable
{
    private final Map<BaseValueBasic<?>, Object> previous = new IdentityHashMap<>();

    private void remember(BaseValueBasic<?> value)
    {
        if (value == null || this.previous.containsKey(value))
        {
            return;
        }

        this.previous.put(value, value.getRuntimeValue());

        if (value instanceof ValuePose pose)
        {
            pose.setRuntimeValue(pose.get().copy());
        }
    }

    private <T> void apply(BaseValueBasic<T> value, KeyframeChannel<T> track, float tick)
    {
        if (!track.isEmpty())
        {
            this.remember(value);
            value.setRuntimeValue(track.interpolate(tick));
        }
    }

    private void apply(Form form, FormProperties tracks, float tick, KeyframeChannel<?> edited, Transform preview)
    {
        for (BaseValue value : tracks.getAll())
        {
            PerLimbService.PoseBonePath bone = PerLimbService.parsePoseBonePath(value.getId());
            BaseValueBasic<?> property = FormUtils.getProperty(form, bone == null ? value.getId() : bone.propertyKey());

            this.remember(property);

            if (property != null)
            {
                Form owner = FormUtils.getForm(property);
                if (owner != null)
                {
                    this.remember(owner.noshadingOpacity);
                }
            }
        }

        boolean previewing = edited != null && edited.getParent() == tracks;
        tracks.applyProperties(form, tick, 1F, false, previewing ? edited : null);
        if (previewing)
        {
            KeyframeChannel sample = new KeyframeChannel(edited.getId(), edited.getFactory());
            sample.insert(tick, preview);
            tracks.applyPreviewProperty(form, sample, tick);
        }
    }

    void apply(Form form, PovHandTracks tracks, float tick)
    {
        this.apply(form, tracks, tick, null, null);
    }

    void apply(Form form, PovHandTracks tracks, float tick, KeyframeChannel<?> edited, Transform preview)
    {
        if (form instanceof ModelForm model)
        {
            this.remember(model.pose);
            this.remember(model.poseOverlay);
            this.apply(model.model, tracks.model, tick);
            this.apply(model.texture, tracks.texture, tick);
            this.apply(model.color, tracks.color, tick);
            if (!tracks.color.isEmpty())
            {
                this.remember(model.noshadingOpacity);
                FormProperties.applyColorMetadata(model, tracks.color.find(tick));
            }
            this.apply(model.pose, tracks.pose, tick);
            if (!tracks.colorOverlay.isEmpty())
            {
                this.remember(model.colorEffects);
                ColorEffects effects = model.colorEffects.get();
                Color paint = tracks.colorOverlay.interpolate(tick);
                SurfaceColor previous = effects.paint();
                SurfaceColor sampled = new SurfaceColor(paint.r, paint.g, paint.b, paint.a, previous.mask(), previous.radius());
                model.colorEffects.setRuntimeValue(new ColorEffects(effects.brightness(), effects.contrast(), effects.hue(),
                    effects.saturation(), effects.mask(), sampled, effects.glow()));
            }
        }

        this.apply(form, tracks.poseTracks, tick, edited, preview);
        this.apply(form, tracks.bodyPartTracks, tick, edited, preview);
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void close()
    {
        for (Map.Entry<BaseValueBasic<?>, Object> entry : this.previous.entrySet())
        {
            BaseValueBasic value = entry.getKey();
            value.setRuntimeValue(entry.getValue());
        }
    }
}
