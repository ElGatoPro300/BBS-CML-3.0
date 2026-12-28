package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;

/**
 * Whether a modifier runs: its eye and the one of its folder are on, and so is its {@code enabled} (keyed, or driven by a rule) at the tick it is
 * read at. The walks and the timeline ask before they call a modifier, so a capability never runs on one that is off and does not ask
 * again. What reads a modifier at other ticks than the one it was called with (a rope that makes its past again) asks here for each. Zero-UI.
 *
 * <p>Two types answer by themselves, as being off is not nothing for them: a Trail that was just switched off fades out, and the Variables are
 * read without the rules, which are what they are about to give.</p>
 */
public final class ModifierGate
{
    private ModifierGate()
    {}

    /** @param env the evaluation the modifier would run in, at its own tick */
    public static boolean open(Modifier modifier, ModifierEnv env)
    {
        return open(modifier, env.keyContext(), env.maps(), env.tick());
    }

    public static boolean open(Modifier modifier, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return !modifier.isMuted() && ModifierParamResolver.resolveBooleanHost(context, maps, modifier.instanceId.get(), "enabled", tick, modifier.enabled.get());
    }
}
