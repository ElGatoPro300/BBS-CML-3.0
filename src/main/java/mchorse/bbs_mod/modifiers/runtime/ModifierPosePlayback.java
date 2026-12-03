package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifierProfiler;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.overrides.ModifierOwnTime;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Applies ephemeral Shake offsets onto form-root / limb / body-part transform
 * copies (never mutates persisted form data).
 *
 * <p>Evaluate order (4i): ancestors' {@code form.modifiers} (outermost first),
 * the form's own {@code form.modifiers}, then the optional context stack, each
 * top→bottom. Composition within a target uses sequential local-frame
 * compose (4l). StructuralWalk (4l-d): one ordered pass dispatches by
 * {@link ModifierScope} to whichever targets are non-null — Form and Limb stay
 * independent matrices; this unifies the walk for future Array/RENDER types.
 *
 * <p>Shake angle is {@code tick×speed + phase}; stack order does not offset the
 * wave, so identical Shakes add up. Reordering matters where composition is
 * non-commutative (rotation, scale, translate after rotation); translate-only
 * Shakes commute. Keyframes stay keyed by {@code instanceId}.
 *
 * <p>Addon authors should implement {@link IModifierType} (scope + evaluate);
 * renderers keep calling the {@code applyTo*} facades. A future single-site
 * pre-pass can call {@link #applyOrdered} with form + pose together.
 */
public final class ModifierPosePlayback
{
    private ModifierPosePlayback()
    {
    }

    /**
     * Limb-scoped Shake onto {@code pose}. Form-scoped instances are ignored
     * here (see {@link #applyToFormTransform}).
     */
    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToPose(pose, form, context, maps, tick, null);
    }

    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyToPose(pose, form, context, maps, tick, contextModifiers, null);
    }

    /**
     * Same as above, restricted to the modifiers {@code accept} lets through
     * ({@code null} lets every one through): a Trail walks the ones after it
     * apart from the ones before it.
     */
    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        Predicate<Modifier> accept
    )
    {
        if (pose == null || pose.transforms.isEmpty())
        {
            return;
        }

        applyOrdered(null, pose, null, null, form, context, maps, tick, contextModifiers, accept);
    }

    /**
     * Limb-scoped Shake onto a <em>copy</em> of a body-part transform when that
     * part is selected under LIMB targets. Form-scoped instances are ignored.
     */
    public static void applyToBodyPartTransform(
        Transform transform,
        Form ownerForm,
        BodyPart part,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToBodyPartTransform(transform, ownerForm, part, context, maps, tick, null);
    }

    public static void applyToBodyPartTransform(
        Transform transform,
        Form ownerForm,
        BodyPart part,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyOrdered(null, null, transform, part, ownerForm, context, maps, tick, contextModifiers);
    }

    /**
     * Form-scoped Shake onto a <em>copy</em> of the form root transform.
     * Limb-scoped instances are ignored here.
     */
    public static void applyToFormTransform(
        Transform transform,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToFormTransform(transform, form, context, maps, tick, null);
    }

    public static void applyToFormTransform(
        Transform transform,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyToFormTransform(transform, form, context, maps, tick, contextModifiers, null);
    }

    /**
     * Same as above, restricted to the modifiers {@code accept} lets through
     * ({@code null} lets every one through). A Trail uses it to apply the
     * modifiers below it apart from the ones above it.
     */
    public static void applyToFormTransform(
        Transform transform,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        Predicate<Modifier> accept
    )
    {
        applyOrdered(transform, null, null, null, form, context, maps, tick, contextModifiers, accept);
    }

    /**
     * StructuralWalk entry: the stacks of the host's ancestors (outermost first),
     * the host's own stack, then the context stack; dispatch by scope to non-null
     * targets. Facades pass a single target; a future Array/RENDER pre-pass may
     * supply form + pose in one call.
     *
     * <p>Only the owner form receives Form scope and its own {@code self}. An
     * ancestor's modifiers (and the context stack, owned by the root form) reach
     * a nested host through Limb targets prefixed with the body-part chain
     * ({@link LimbTarget}, e.g. {@code bp/3/limb/head}).
     */
    public static void applyOrdered(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyOrdered(formTransform, pose, bodyPartTransform, bodyPart, form, context, maps, tick, contextModifiers, null);
    }

    /**
     * @param accept which modifiers run ({@code null}: all of them)
     */
    public static void applyOrdered(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers,
        Predicate<Modifier> accept
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return;
        }

        if (formTransform == null && pose == null && (bodyPartTransform == null || bodyPart == null))
        {
            return;
        }

        if (!hasModifiers(form.modifiers) && !hasModifiers(contextModifiers)
            && !ModifierHostChain.anyAncestorHasModifiers(form))
        {
            return;
        }

        long start = ModifierProfiler.start();
        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Map<Modifier, Float> ticks = form.modifierPlayback.getModifierTicks();

        /* The context stack is owned by the root form of the tree; its anchored
         * modifiers interleave with the root stack, the rest run last. */
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);
        ModifierRuleHost.prepareForInstance(
            maps, context, tick, ModifierEvaluationOrder.merge(owner.modifiers, contextModifiers), form.modifierPlayback.getInstance()
        );

        ModifierEvaluationOrder.Split split = ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );
        List<Modifier> order = ModifierStackWalk.stepOrder(form, chain, split);

        for (int i = 0; i < chain.depth(); i++)
        {
            walkStack(
                form, formTransform, pose, bodyPartTransform, bodyPart,
                i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped(),
                chain.prefixFrom(i), chain.uidPathFrom(i), context, maps, tick, ticks, order, accept
            );
        }

        if (chain.depth() > 0)
        {
            walkStack(
                form, formTransform, pose, bodyPartTransform, bodyPart,
                form.modifiers.getAllTyped(), "", "", context, maps, tick, ticks, order, accept
            );
        }
        else
        {
            walkStack(
                form, formTransform, pose, bodyPartTransform, bodyPart,
                split.head(), "", "", context, maps, tick, ticks, order, accept
            );
        }

        walkStack(
            form, formTransform, pose, bodyPartTransform, bodyPart,
            split.tail(), chain.prefixFrom(0), chain.uidPathFrom(0), context, maps, tick, ticks, order, accept
        );

        ModifierProfiler.end(ModifierProfiler.Section.POSE_WALK, start);
    }

    /**
     * @param prefix        body-part chain from the stack owner to the host ({@code ""} for the owner)
     * @param positionPath   stable property-path prefix from the stack owner to the host (for pose-binding paths)
     */
    private static void walkStack(
        Form form,
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        List<Modifier> stack,
        String prefix,
        String positionPath,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float baseTick,
        Map<Modifier, Float> ticks,
        List<Modifier> order,
        Predicate<Modifier> accept
    )
    {
        PoseTarget target = new PoseTarget(form, formTransform, pose, bodyPartTransform, bodyPart, prefix, positionPath);
        InstanceContext instance = form.modifierPlayback.getInstance();

        for (Modifier modifier : stack)
        {
            if (!(modifier instanceof IPoseModifier effect) || accept != null && !accept.test(modifier))
            {
                continue;
            }

            float tick = ticks == null ? baseTick : ticks.getOrDefault(modifier, baseTick);

            /* A rule on the time of the modifier replaces or shifts the tick it reads its own keys at, before the Step snaps it */
            tick = ModifierOwnTime.resolveHost(maps, modifier.instanceId.get(), tick);

            /* The modifiers after a Step read the stepped time of the form */
            if (order != null)
            {
                tick = StepTimeline.formTime(order, modifier, context, maps, tick);
            }

            effect.applyPose(target, new ModifierEnv(tick, context, maps, instance));
        }
    }

    private static boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
    }

}
