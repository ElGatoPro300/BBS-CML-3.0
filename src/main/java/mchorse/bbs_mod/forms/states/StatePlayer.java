package mchorse.bbs_mod.forms.states;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureLayers;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.step.StepProperties;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.interps.Lerps;

public class StatePlayer
{
    private AnimationState state;
    private int tick;

    private boolean kill;
    private int killTimer;
    private boolean first = true;

    public StatePlayer(AnimationState state)
    {
        this.state = state;
    }

    public AnimationState getState()
    {
        return this.state;
    }

    public boolean canBeRemoved()
    {
        if (this.kill)
        {
            return this.killTimer <= 0;
        }

        if (this.state.main.get() || this.state.looping.get())
        {
            return false;
        }

        return this.tick >= this.state.duration.get();
    }

    public void update()
    {
        this.tick += 1;

        if ((this.state.main.get() || this.state.looping.get()) && this.tick >= this.state.duration.get())
        {
            this.tick = this.state.offset.get();
            this.first = false;
        }

        if (this.kill)
        {
            this.killTimer -= 1;
        }
    }

    public void assignValues(Form form, float transition)
    {
        float t = this.tick + transition;
        int duration = this.state.duration.get();
        float blend = Lerps.envelope(t, 0, this.state.fadeIn.get(), duration - this.state.fadeOut.get(), duration);

        if (this.state.looping.get())
        {
            blend = this.first ? Lerps.envelope(t, 0, this.state.fadeIn.get(), duration, duration) : 1F;
            blend *= this.kill ? (this.killTimer - transition) / (float) this.state.fadeOut.get() : 1F;
        }

        /* A Step Interpolation of the form steps the keyed properties of the state */
        ModifierTimeline timeline = ModifierTimeline.of(form.modifiers, this.state.contextModifiers, ModifierKeyframeContext.ANIMATION_STATE, this.state.modifierKeyframes);

        StepProperties.apply(this.state.properties, form, form, timeline, t, blend);

        /* A Trail copy holds the frame it was shifted to: arming it again would show the copy at the present time */
        if (form.modifierPlayback.isHeld())
        {
            return;
        }

        form.modifierPlayback.set(
            ModifierKeyframeContext.ANIMATION_STATE,
            this.state.modifierKeyframes,
            t,
            this.state.contextModifiers
        );
        form.modifierPlayback.setBlend(blend);
        ModifierReplayOverlay.stackPropertyOverlays(
            form,
            ModifierKeyframeContext.ANIMATION_STATE,
            this.state.modifierKeyframes,
            t,
            this.state.contextModifiers
        );
    }

    public void resetValues(Form form)
    {
        this.state.properties.resetProperties(form);

        /* A Trail copy keeps the layers of the time it holds until it is released */
        if (!form.modifierPlayback.isHeld())
        {
            OverlayTextureLayers.clear(form, ValueLink.Layer.STATE);
        }
    }

    public void expire()
    {
        this.kill = true;
        this.killTimer = this.state.fadeOut.get();
    }
}
