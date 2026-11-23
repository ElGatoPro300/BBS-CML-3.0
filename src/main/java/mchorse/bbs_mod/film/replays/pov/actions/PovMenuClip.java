package mchorse.bbs_mod.film.replays.pov.actions;

import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Paused, death and sleep menus use native source-local tracks, not live screens. */
public final class PovMenuClip extends PovScreenClip
{
    public final ValueList<PovMenuButton> buttons = new ValueList<>("buttons")
    {
        @Override
        protected PovMenuButton create(String id)
        {
            return new PovMenuButton(id);
        }
    };
    public final KeyframeChannel<PovText> message = this.channel("message", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<PovText> score = this.channel("score", KeyframeFactories.POV_TEXT);
    public final KeyframeChannel<Float> shade = this.channel("shade", KeyframeFactories.FLOAT);

    public static float sleepOpacity(int timer)
    {
        return Math.max(0F, Math.min(1F, timer > 100 ? 1F - (timer - 100) / 10F : timer / 100F));
    }

    public PovMenuClip()
    {
        super("game_menu");
        this.add(this.buttons);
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
