package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;

import java.util.List;
import java.util.Map;

/**
 * The time each modifier of a walk reads its keys at. Every walk over a stack asks here, so a modifier has the same time in all of
 * them. The recipe, in order:
 * <ol>
 *     <li>the tick of the walk, or the one a generator gave the modifier for the copy being drawn;</li>
 *     <li>a Variables rule on the {@code time} of the modifier replaces or shifts it ({@link ModifierOwnTime});</li>
 *     <li>the modifiers before it that change the time of what the walk reads, such as a Step ({@link ModifierTimeline}).</li>
 * </ol>
 * The rules have to be prepared before the first question. One clock serves one walk. Zero-UI.
 */
public final class ModifierClock
{
    private final ModifierEnv base;
    private final Map<Modifier, Float> ticks;
    private final ModifierTimeline timeline;
    private final TimeTarget target;

    /**
     * @param base   the evaluation of the walk, at its own tick
     * @param ticks  the ticks a generator gave to some modifiers for the copy being drawn, or {@code null}
     * @param order  the modifiers in the order they run, or {@code null} when it is known that none changes the time
     * @param target what the walk reads: {@link TimeTarget#MODIFIER} for the pose, the properties and the tables of a form, a channel or a
     *               clip track for the walks on those
     */
    public ModifierClock(ModifierEnv base, Map<Modifier, Float> ticks, List<Modifier> order, TimeTarget target)
    {
        this.base = base;
        this.ticks = ticks;
        this.timeline = ModifierTimeline.of(order, base.keyContext(), base.maps());
        this.target = target;
    }

    /** The tick a modifier reads its keys at. */
    public float tickOf(Modifier modifier)
    {
        float tick = this.ticks == null ? this.base.tick() : this.ticks.getOrDefault(modifier, this.base.tick());

        return this.timeline.timeOf(this.target, ModifierOwnTime.resolveHost(this.base.maps(), modifier.instanceId.get(), tick), modifier);
    }

    /** The evaluation a modifier runs in: the one of the walk, at the tick of the modifier. */
    public ModifierEnv envOf(Modifier modifier)
    {
        return this.envOf(modifier, this.base);
    }

    /**
     * The same, over the evaluation of one of the stacks of the walk.
     *
     * @param stack the evaluation of the walk with what only that stack has (a framebuffer form in between)
     */
    public ModifierEnv envOf(Modifier modifier, ModifierEnv stack)
    {
        float tick = this.tickOf(modifier);

        return tick == stack.tick() ? stack : stack.withTick(tick);
    }
}
