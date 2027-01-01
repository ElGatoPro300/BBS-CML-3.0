package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.runtime.LimbReach;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameCache;
import mchorse.bbs_mod.modifiers.runtime.ModifierFrameClock;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the constraints ask for on a form of a tree at the moment it is armed for, in the order of the list: on the form itself, when it is a
 * body part, and on its bones. A whole replay is not here: that is {@link ConstraintTable}. Zero-UI.
 *
 * @param base  the ones that move the body part
 * @param bones the ones that move its bones
 */
public record LimbConstraints(List<LimbConstraint> base, List<LimbConstraint> bones)
{
    public static final LimbConstraints NONE = new LimbConstraints(List.of(), List.of());

    /** @param live the clock of a form that nothing armed */
    public static LimbConstraints of(Form form, float live)
    {
        if (!has(form))
        {
            return NONE;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;
        float tick = frame.isExplicit() ? frame.getTick() : live;
        long now = ModifierFrameClock.frame();
        LimbConstraints known = ModifierFrameCache.enabled() ? frame.getCache().constraints(now, frame.getGeneration(), tick) : null;

        if (known == null)
        {
            known = collect(form, tick);
            frame.getCache().storeConstraints(now, frame.getGeneration(), tick, known);
        }

        return known;
    }

    private static LimbConstraints collect(Form form, float tick)
    {
        ModifierPlaybackFrame frame = form.modifierPlayback;
        List<LimbConstraint> base = new ArrayList<>();
        List<LimbConstraint> bones = new ArrayList<>();
        boolean part = ConstraintMember.isBodyPart(form);

        ModifierStackWalk.walk(
            form,
            frame.isExplicit() ? frame.getContext() : ModifierKeyframeContext.FORM_DEFAULTS,
            frame.isExplicit() ? frame.getMaps() : null,
            tick,
            frame.isExplicit() ? frame.getContextModifiers() : null,
            (modifier) -> modifier instanceof IConstraintModifier,
            (modifier, place, env) ->
            {
                String owner = getOwnerPath(form, place.prefix());
                float whole = part ? ConstraintTable.getBaseWeight(modifier, place.prefix(), env) : 0F;
                Map<String, Float> weights = modifier.targetFilter.getScope() == ModifierScope.LIMB ? LimbReach.weights(modifier, env, place.prefix()) : Map.of();

                ((IConstraintModifier) modifier).contributeConstraint((source, uid, member, influence, places, goal) ->
                {
                    add(base, form, owner, source, "", uid, member, influence * whole, goal);
                    weights.forEach((limb, weight) ->
                    {
                        if (!limb.equals(LimbTarget.SELF_SEGMENT))
                        {
                            add(bones, form, owner, source, LimbTarget.parse(limb).getBone(), uid, member, influence * weight, goal);
                        }
                    });
                }, env);
            }
        );

        return base.isEmpty() && bones.isEmpty() ? NONE : new LimbConstraints(List.copyOf(base), List.copyOf(bones));
    }

    /** A constraint without the target it needs, or with the root of its own form as one, asks for nothing. */
    private static void add(
        List<LimbConstraint> constraints, Form form, String owner, Modifier source, String bone, String uid, String member, float influence, ConstraintGoal goal
    )
    {
        Replay replay = form.modifierPlayback.getReplay();
        boolean itself = !uid.isEmpty() && replay != null && uid.equals(replay.uid.get());
        String target = uid.isEmpty() ? (member.isEmpty() ? null : ConstraintMember.toRoot(owner, member)) : member;

        if (!goal.needsTarget())
        {
            target = "";
        }

        if (influence > 0F && target != null)
        {
            constraints.add(new LimbConstraint(source, bone, itself ? "" : uid, target, Math.min(1F, influence), goal));
        }
    }

    /** Where the form that has a stack is in the tree: as many forms over this one as body parts there are in the prefix. */
    private static String getOwnerPath(Form form, String prefix)
    {
        LimbTarget limb = LimbTarget.parse(prefix + LimbTarget.SELF_SEGMENT);
        Form owner = form;

        for (int i = limb == null ? 0 : limb.getChain().size(); i > 0; i--)
        {
            owner = ((BodyPart) owner.getParent()).getManager().getOwner();
        }

        return FormUtils.getPath(owner);
    }

    /** Whether some constraint could reach a form, on or off: one without them pays only for looking at the lists. */
    public static boolean has(Form form)
    {
        if (!ModifiersFeatures.areConstraintsEnabled())
        {
            return false;
        }

        if (form.modifierPlayback.isExplicit() && ConstraintTable.has(form.modifierPlayback.getContextModifiers()))
        {
            return true;
        }

        for (Form at = form; at != null; at = at.getParent() instanceof BodyPart part && part.getManager() != null ? part.getManager().getOwner() : null)
        {
            if (ConstraintTable.has(at.modifiers))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether some constraint with a target could reach some form of a tree. The ones without one need nothing from the rest of the scene. */
    public static boolean hasAny(Form root)
    {
        if (root == null || !ModifiersFeatures.areConstraintsEnabled())
        {
            return false;
        }

        return root.modifierPlayback.isExplicit() && hasTargets(root.modifierPlayback.getContextModifiers()) || hasOwn(root);
    }

    private static boolean hasTargets(ModifierStack stack)
    {
        return stack != null && stack.getAllTyped().stream().anyMatch((modifier) -> modifier instanceof IConstraintModifier && !(modifier instanceof LimitRotationModifier));
    }

    private static boolean hasOwn(Form form)
    {
        if (hasTargets(form.modifiers))
        {
            return true;
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && hasOwn(part.getForm()))
            {
                return true;
            }
        }

        return false;
    }
}
