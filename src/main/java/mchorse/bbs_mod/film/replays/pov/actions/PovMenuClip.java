package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Paused, death and sleep menus use native source-local tracks, not live screens. */
public final class PovMenuClip extends PovVisualClip
{
    public final ValueString type = new ValueString("type", "game_menu");
    public final ValueInt canvasWidth = new ValueInt("canvas_width", 320, 1, 8192);
    public final ValueInt canvasHeight = new ValueInt("canvas_height", 240, 1, 8192);
    public final ValueList<PovMenuButton> buttons = new ValueList<>("buttons")
    {
        @Override
        protected PovMenuButton create(String id)
        {
            return new PovMenuButton(id);
        }
    };
    public final KeyframeChannel<PovText> heading = this.channel("heading", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<PovText> message = this.channel("message", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<PovText> score = this.channel("score", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<Float> shade = this.channel("shade", KeyframeFactories.FLOAT);
    public final KeyframeChannel<Boolean> cursorVisible = this.channel("cursor_visible", KeyframeFactories.BOOLEAN);
    public final KeyframeChannel<Double> cursorX = this.channel("cursor_x", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> cursorY = this.channel("cursor_y", KeyframeFactories.DOUBLE);

    public static float sleepOpacity(int timer)
    {
        return Math.max(0F, Math.min(1F, timer > 100 ? 1F - (timer - 100) / 10F : timer / 100F));
    }

    public PovMenuClip()
    {
        super(320, 240);
        this.add(this.type);
        this.add(this.canvasWidth);
        this.add(this.canvasHeight);
        this.add(this.buttons);
        this.layout.uniform.anchorX.set(0D);
        this.layout.uniform.anchorY.set(0D);
        this.layout.uniform.windowX.set(0D);
        this.layout.uniform.windowY.set(0D);
        this.layout.uniform.y.set(0D);
        this.layout.uniform.width.set(100D);
        this.layout.uniform.height.set(100D);
        this.duration.set(100);
    }

    public PovMenuButton button(int index)
    {
        while (this.buttons.getList().size() <= index)
        {
            this.buttons.add(new PovMenuButton(String.valueOf(this.buttons.getList().size())));
        }
        return this.buttons.getList().get(index);
    }

    @Override
    protected Clip create()
    {
        return new PovMenuClip();
    }
}
