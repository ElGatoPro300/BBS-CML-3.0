package mchorse.bbs_mod.cubic.animation;

/** Caches immutable playback inputs without allocating a merged library on every render pass. */
public final class AnimationConfigResolver
{
    private ActionsConfig defaults;
    private ActionsConfig overrides;
    private ActionsConfig resolved;

    public ActionsConfig resolve(ActionsConfig defaults, ActionsConfig overrides)
    {
        if (this.resolved == null || !defaults.equals(this.defaults) || !overrides.equals(this.overrides))
        {
            this.defaults = new ActionsConfig();
            this.defaults.copy(defaults);
            this.overrides = new ActionsConfig();
            this.overrides.copy(overrides);
            this.resolved = ActionsConfig.resolve(this.defaults, this.overrides);
        }
        return this.resolved;
    }
}
