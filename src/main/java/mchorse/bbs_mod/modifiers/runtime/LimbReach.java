package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What of the form being drawn a modifier with the Form or the Limb scope reaches: the whole form, or some of its limbs
 * (canonical limb target ids, relative to that form). Shared by the capabilities that collect into a per-form table
 * (outlines, colours). Pure Java.
 *
 * @param whole whether the whole form is reached (limbs are then ignored)
 * @param limbs the limbs reached, as {@code limb/<bone>}
 */
public record LimbReach(boolean whole, List<String> limbs)
{
    public static final LimbReach NONE = new LimbReach(false, List.of());
    public static final LimbReach WHOLE = new LimbReach(true, List.of());

    public LimbReach
    {
        limbs = List.copyOf(limbs);
    }

    public boolean isNone()
    {
        return !this.whole && this.limbs.isEmpty();
    }

    /**
     * The places of the form a modifier gives something off from: none when the Form scope reaches the whole form, so the
     * modifier decides where. With the Limb scope the limbs reached, and the base transform when the whole form is reached
     * too, as one more place beside the bones. Shared by the ropes and the particles.
     */
    public List<String> places(Modifier modifier)
    {
        if (modifier.targetFilter.getScope() != ModifierScope.LIMB)
        {
            return List.of();
        }

        List<String> places = new ArrayList<>(this.limbs);

        if (this.whole)
        {
            places.add(LimbTarget.SELF_SEGMENT);
        }

        return places;
    }

    /**
     * @param prefix the body-part chain from the owner of the stack to the form being drawn ({@code ""} when the stack is
     *               the form's own)
     */
    public static LimbReach of(Modifier modifier, ModifierEnv env, String prefix)
    {
        return of(modifier, env, prefix, modifier.targetFilter.getScope());
    }

    /**
     * @param scope the scope to read the reach as, which is not the stored one when the scope of the modifier is keyed (a
     *              modifier with a weight on both scopes at once reaches the form and its limbs)
     */
    public static LimbReach of(Modifier modifier, ModifierEnv env, String prefix, ModifierScope scope)
    {

        if (scope == ModifierScope.FORM)
        {
            /* The owner form, and the forms that hang from it when the modifier includes the body parts (not the ones a framebuffer form draws into its own target) */
            return prefix.isEmpty() || modifier.targetFilter.includeBodyParts.get() && !env.framebufferBoundary() ? WHOLE : NONE;
        }

        if (scope != ModifierScope.LIMB)
        {
            return NONE;
        }

        List<String> limbs = new ArrayList<>();
        boolean whole = false;
        String id = modifier.instanceId.get();
        Set<String> targets = modifier.targetFilter.targets.get();

        /* The stored limbs, the ones keyed per limb, and the ones a rule brings in: each is in when its weight reaches the threshold */
        Set<String> candidates = new HashSet<>(ModifierTargetWeights.collectCandidatePaths(targets, env.maps(), id));
        ModifierOverrides overrides = env.overrides();

        if (overrides != null)
        {
            candidates.addAll(overrides.setMembers(id, ModifierTargetWeights.TARGETS_PARAM));
        }

        for (String path : candidates)
        {
            if (!path.startsWith(prefix))
            {
                continue;
            }

            float weight = ModifierTargetWeights.resolve(env.keyContext(), env.maps(), id, path, env.tick(), targets);

            if (weight < ModifierTargetWeights.ON_THRESHOLD)
            {
                continue;
            }

            /* Relative to the form being drawn: its own limbs only, not the ones of the forms below it */
            String local = path.substring(prefix.length());

            if (local.equals(LimbTarget.SELF_SEGMENT))
            {
                whole = true;
            }
            else if (local.startsWith(LimbTarget.LIMB_SEGMENT + "/"))
            {
                limbs.add(local);
            }
        }

        return new LimbReach(whole, limbs);
    }
}
