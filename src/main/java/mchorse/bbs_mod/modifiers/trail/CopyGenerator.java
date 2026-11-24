package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;

import java.util.List;

/**
 * A modifier that draws the form again as copies (the Trail). It is what the render
 * adapters, the timing of the stack and the limb filter know about a generator: the
 * modifier itself, the two options that change how its copies are drawn, whether it
 * draws at a tick and the planner level it adds to the nesting. Zero-UI.
 */
public interface CopyGenerator
{
    /** The modifier of the stack this generator is. */
    Modifier modifier();

    /** Scope Form: the copies also draw the body parts of the form (read at a tick: a generator may key it). */
    boolean copiesBodyParts(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);

    /** The modifiers after the generator evaluate at the time of the copy instead of the current tick. */
    boolean laterUsesCopyTime(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);

    /** The scope the generator works in at a tick: the stored one, or the one its keyed scope weights give. */
    ModifierScope scope(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);

    /**
     * @param ordered the modifiers in evaluation order
     * @return whether the generator has copies to draw at the tick (its fade included)
     */
    boolean drawsCopies(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick);

    /**
     * The level this generator adds to the nesting.
     *
     * @param firstTick     first time the form existed
     * @param tick          the current tick
     * @param allowDistance whether a path exists (false: Distance spacing falls back to Time)
     * @param environment   what the adapter hands over (axes, size of the form, offset objects), or {@code null} for the defaults
     */
    CopyNesting.Level level(
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        double firstTick,
        float tick,
        boolean allowDistance,
        CopyEnvironment environment
    );
}
