package mchorse.bbs_mod.ui.utils.animation;

/** Retargetable scalar transition; starts each new move at the currently drawn value. */
public final class UIAnimatedValue
{
    private final UIAnimation animation = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);
    private boolean initialized;
    private float from;
    private float target;
    private float current;

    public float update(float target)
    {
        if (!this.initialized || !UIAnimations.isEnabled())
        {
            this.initialized = true;
            this.target = target;
            this.current = target;
            this.animation.set(1F);
            return target;
        }

        if (target != this.target)
        {
            this.from = this.current;
            this.target = target;
            this.animation.set(0F).forward();
        }

        if (this.current != this.target)
        {
            this.current = this.from + (this.target - this.from) * this.animation.update();
        }

        return this.current;
    }
}
