package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.film.replays.pov.PovTrackGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Editable button presentation, deliberately without a gameplay callback. */
public final class PovMenuButton extends PovTrackGroup
{
    public final KeyframeChannel<PovText> text = this.channel("text", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<Boolean> active = this.channel("active", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Boolean> visible = this.channel("visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Double> x = this.channel("x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> y = this.channel("y", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> width = this.channel("width", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> height = this.channel("height", KeyframeFactories.DOUBLE);

    public PovMenuButton(String id)
    {
        super(id);
    }
}
