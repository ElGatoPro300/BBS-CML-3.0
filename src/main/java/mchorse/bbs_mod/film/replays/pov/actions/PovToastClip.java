package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Recorded notification presentation; no advancement, recipe or tutorial gameplay state. */
public final class PovToastClip extends PovVisualClip
{
    public final ValueString type = new ValueString("type", "advancement");
    public final ValueString tutorialIcon = new ValueString("tutorial_icon", "MOVEMENT_KEYS");
    public final KeyframeChannel<String> heading = this.channel("heading", KeyframeFactories.STRING);
    public final KeyframeChannel<String> message = this.channel("message", KeyframeFactories.STRING);
    public final KeyframeChannel<String> item = this.channel("item", KeyframeFactories.ITEM_SNAPSHOT);
    public final KeyframeChannel<Float> progress = this.channel("progress", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> progressVisible = this.channel("progress_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Color> headingColor = this.channel("heading_color", KeyframeFactories.COLOR);

    public PovToastClip()
    {
        super(160, 32);
        this.add(this.type);
        this.add(this.tutorialIcon);
        this.layout.uniform.anchorX.set(1D);
        this.layout.uniform.windowX.set(1D);
        this.layout.uniform.anchorY.set(0D);
        this.layout.uniform.windowY.set(0D);
        this.layout.uniform.x.set(-4D);
        this.layout.uniform.y.set(4D);
        this.duration.set(100);
    }

    @Override
    protected Clip create()
    {
        return new PovToastClip();
    }
}
