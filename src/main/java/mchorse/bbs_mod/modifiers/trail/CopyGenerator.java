package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;

import org.joml.Vector3d;

import java.util.List;
import java.util.Map;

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

    /** @return how much each limb its copies show is chosen in the Limb scope, by target id, above 0 */
    default Map<String, Float> limbs(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return CopyReach.chosen(this.modifier(), context, maps, tick);
    }

    /** Whether a chosen bone brings along the ones that hang from it. */
    default boolean takesLimbsWhole()
    {
        return false;
    }

    /** Whether its copies hide, or come closer, by how the limbs move. */
    default boolean measuresLimbs(ModifierKeyframeMaps maps)
    {
        return false;
    }

    /** Whether the poses of the past have to be kept to measure them. */
    default boolean keepsLimbs(ModifierKeyframeMaps maps)
    {
        return this.measuresLimbs(maps);
    }

    /**
     * How fast a limb has to go for a copy to show it.
     *
     * @return {@code null} when its copies show all their limbs, also the ones that stand still
     */
    default MotionSettings moves(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return null;
    }

    /** @return how many times the size of the form, on each axis, the last of the copies {@link #moves} is asked for is; the ones before go from the form to it */
    default Vector3d lastSize(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return new Vector3d(1D);
    }

    /** Which motion of the limbs counts when it measures them. */
    default MotionFrame measuredFrame()
    {
        return MotionFrame.WORLD;
    }

    /** A step of the actor longer than this (blocks in a tick) is a cut, and not travel; 0 disables the check. */
    default double cutDistance()
    {
        return 8D;
    }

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
