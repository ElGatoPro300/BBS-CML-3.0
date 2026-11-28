package mchorse.bbs_mod.ui.framework.notifications;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.utils.animation.UIAnimatedValue;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.Interpolations;

public class Notification
{
    public static final int TOTAL_LENGTH = 80;

    public IKey message;
    public int background;
    public int color;

    public int tick;
    private final UIAnimatedValue position = new UIAnimatedValue();

    public Notification(IKey message, int background, int color)
    {
        this.message = message;
        this.background = background | Colors.A100;
        this.color = color| Colors.A100;

        this.tick = TOTAL_LENGTH;
    }

    public boolean isExpired()
    {
        return this.tick <= 0;
    }

    public int position(int target)
    {
        return Math.round(this.position.update(target));
    }

    public float getEnterFactor(float transition)
    {
        if (!UIAnimations.isEnabled())
        {
            return 1F;
        }

        float ramp = UIAnimations.DURATION / 30F;
        float elapsed = TOTAL_LENGTH - (this.tick - transition);
        float factor = MathUtils.clamp(elapsed / ramp, 0F, 1F);

        return (float) Interpolations.CUBIC_OUT.interpolate(0F, 1F, factor);
    }

    public float getOpacity(float transition)
    {
        if (!UIAnimations.isEnabled())
        {
            return 1F;
        }

        float enterRamp = UIAnimations.DURATION / 40F;
        float exitRamp = UIAnimations.DURATION / 15F;
        float remaining = this.tick - transition;
        float elapsed = TOTAL_LENGTH - remaining;
        float enterAlpha = (float) Interpolations.QUAD_OUT.interpolate(0F, 1F, MathUtils.clamp(elapsed / enterRamp, 0F, 1F));
        float exitAlpha = (float) Interpolations.QUAD_INOUT.interpolate(0F, 1F, MathUtils.clamp(remaining / exitRamp, 0F, 1F));

        return Math.min(enterAlpha, exitAlpha);
    }

    public void update()
    {
        this.tick -= 1;
    }
}
