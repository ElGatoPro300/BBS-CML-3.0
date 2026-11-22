package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Shared source canvas, translated heading and pointer contract for full-screen POV presentations. */
public abstract class PovScreenClip extends PovVisualClip
{
    public final ValueString type;
    public final ValueInt canvasWidth = new ValueInt("canvas_width", 320, 1, 8192);
    public final ValueInt canvasHeight = new ValueInt("canvas_height", 240, 1, 8192);
    public final KeyframeChannel<PovText> heading = this.channel("heading", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<Boolean> cursorVisible = this.channel("cursor_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Double> cursorX = this.channel("cursor_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> cursorY = this.channel("cursor_y", KeyframeFactories.DOUBLE);

    protected PovScreenClip(String type)
    {
        super(320, 240);
        /* The clip factory owns "type" for its registered clip ID. */
        this.type = new ValueString("pov_type", type);
        this.add(this.type);
        this.add(this.canvasWidth);
        this.add(this.canvasHeight);
        this.layout.uniform.anchorX.set(0D);
        this.layout.uniform.anchorY.set(0D);
        this.layout.uniform.windowX.set(0D);
        this.layout.uniform.windowY.set(0D);
        this.layout.uniform.y.set(0D);
        this.layout.uniform.width.set(100D);
        this.layout.uniform.height.set(100D);
        this.duration.set(100);
    }

    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data instanceof MapType map && !map.has(this.type.getId()))
        {
            String legacy = map.getString("type");

            if (!legacy.isEmpty() && !legacy.startsWith("bbs:pov_"))
            {
                this.type.set(legacy);
            }
        }
    }
}
