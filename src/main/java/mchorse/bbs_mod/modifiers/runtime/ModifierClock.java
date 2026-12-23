package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.step.StepTimeline;

import java.util.List;
import java.util.Map;

/**
 * The time each modifier of a walk reads its keys at. Every walk over a stack asks here, so a modifier has the same time in all of
 * them. The recipe, in order:
 * <ol>
 *     <li>the tick of the walk, or the one a generator gave the modifier for the copy being drawn;</li>
 *     <li>a Variables rule on the {@code time} of the modifier replaces or shifts it ({@link ModifierOwnTime});</li>
 *     <li>the Steps before the modifier snap it, when they cover what the walk reads ({@link StepTimeline}).</li>
 * </ol>
 * The rules have to be prepared before the first question. One clock serves one walk. Zero-UI.
 */
public final class ModifierClock
{
    /** What the walk reads, which decides the Steps that count. */
    private enum Reads
    {
        FORM, CHANNEL, CLIP
    }

    private final ModifierEnv base;
    private final Map<Modifier, Float> ticks;
    /** The modifiers in the order they run; {@code null} without a Step, the common case. */
    private final List<Modifier> order;
    private final Reads reads;
    private final String clip;
    private final String track;

    /**
     * The walks on the pose, the properties and the tables of a form.
     *
     * @param base  the evaluation of the walk, at its own tick
     * @param ticks the ticks a generator gave to some modifiers for the copy being drawn, or {@code null}
     * @param order the modifiers in the order they run, or {@code null} when it is known that none is a Step
     */
    public static ModifierClock form(ModifierEnv base, Map<Modifier, Float> ticks, List<Modifier> order)
    {
        return new ModifierClock(base, ticks, order, Reads.FORM, null, null);
    }

    /** The walk on a numeric channel of the entity. */
    public static ModifierClock channel(ModifierEnv base, Map<Modifier, Float> ticks, List<Modifier> order, String track)
    {
        return new ModifierClock(base, ticks, order, Reads.CHANNEL, null, track);
    }

    /** The walk on a track of a camera clip (no copies there). */
    public static ModifierClock clip(ModifierEnv base, List<Modifier> order, String clip, String track)
    {
        return new ModifierClock(base, null, order, Reads.CLIP, clip, track);
    }

    private ModifierClock(ModifierEnv base, Map<Modifier, Float> ticks, List<Modifier> order, Reads reads, String clip, String track)
    {
        this.base = base;
        this.ticks = ticks;
        this.order = StepTimeline.hasStep(order) ? order : null;
        this.reads = reads;
        this.clip = clip;
        this.track = track;
    }

    /** The tick a modifier reads its keys at. */
    public float tickOf(Modifier modifier)
    {
        float tick = this.ticks == null ? this.base.tick() : this.ticks.getOrDefault(modifier, this.base.tick());

        tick = ModifierOwnTime.resolveHost(this.base.maps(), modifier.instanceId.get(), tick);

        if (this.order == null)
        {
            return tick;
        }

        return switch (this.reads)
        {
            case FORM -> StepTimeline.formTime(this.order, modifier, this.base.keyContext(), this.base.maps(), tick);
            case CHANNEL -> StepTimeline.channelTime(this.order, modifier, this.base.keyContext(), this.base.maps(), this.track, tick);
            case CLIP -> StepTimeline.clipTime(this.order, modifier, this.base.keyContext(), this.base.maps(), this.clip, this.track, tick);
        };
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
