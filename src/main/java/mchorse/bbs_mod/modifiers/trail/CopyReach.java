package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * What the copies of a generator in the Limb scope show of the forms of an actor: the chosen bones of any of them, the body parts that hang from a chosen bone, and a whole form with
 * all that hangs from it when its base transform is the one that was chosen. What is not here is not drawn. Zero-UI.
 */
public final class CopyReach
{
    /** A limb is hidden up to this weight. */
    public static final float HIDDEN = 1.0E-3F;

    /** What is known of the bones of a form. */
    public interface Bones
    {
        /** @return for each bone of a form, the one whose choice it follows: itself, the one it hangs from when nobody can choose it, or an empty text. None for a form without bones */
        Map<String, String> of(Form form);

        /** @return the bone a bone hangs from, or {@code null} for none */
        default String above(Form form, String bone)
        {
            return null;
        }

        /** @return whether each bone can have an opacity of its own; if not, it is there or not */
        boolean fades(Form form);
    }

    /** How much of what a copy shows of a bone is left, 0 to 1; {@link PieceReach#FORM} is a form without bones, or what is outside of them. */
    @FunctionalInterface
    public interface Part
    {
        float of(Form form, String bone);
    }

    /**
     * What is shown of a form.
     *
     * @param whole how much of all of it, 0 to 1: its base transform was chosen, or what it hangs from brings it
     * @param self  whether its own base transform was chosen
     * @param bones how much each bone was chosen by itself, 0 to 1. All the bones are there, but for a form that is shown whole, which does not look at them
     * @param fades see {@link Bones#fades}
     * @param faint the opacity of all of it, for a form whose bones cannot have one of their own
     */
    public record Shown(float whole, boolean self, Map<String, Float> bones, boolean fades, float faint)
    {
        public Shown(float whole, boolean self, Map<String, Float> bones, boolean fades)
        {
            this(whole, self, bones, fades, 1F);
        }

        private static boolean isSeen(float weight)
        {
            return weight > HIDDEN;
        }

        /** @return the bones that were chosen by themselves */
        public Set<String> limbs()
        {
            Set<String> limbs = new HashSet<>();

            this.bones.forEach((bone, weight) ->
            {
                if (isSeen(weight))
                {
                    limbs.add(bone);
                }
            });

            return limbs;
        }

        private boolean hasLimbs()
        {
            return this.bones.values().stream().anyMatch(Shown::isSeen);
        }

        /** Whether nothing of the form itself is seen: it is only there because of something that hangs from it. */
        public boolean isHidden()
        {
            return !isSeen(this.whole) && !this.hasLimbs();
        }

        /** @return the opacity the form is drawn with; the one of its bones is apart ({@link #weights}) when they can have it */
        public float opacity()
        {
            return !this.bones.isEmpty() && (this.fades || this.hasLimbs()) ? this.faint : this.whole;
        }

        /** @return how much is seen of each bone, and of what is outside of them ({@link PieceReach#FORM}); {@code null} for all of it */
        public Map<String, Float> weights()
        {
            if (this.whole >= 1F)
            {
                return null;
            }

            boolean whether = !this.fades && this.hasLimbs();
            Map<String, Float> weights = new HashMap<>();

            this.bones.forEach((bone, weight) -> weights.put(bone, whether ? isSeen(Math.max(this.whole, weight)) ? 1F : 0F : Math.max(this.whole, weight)));
            weights.merge(PieceReach.FORM, whether && isSeen(this.whole) ? 1F : this.whole, Math::max);

            return weights;
        }

        /** @return the bones that are drawn, for a form whose bones are there or not; {@code null} for all of them */
        public Set<String> drawn()
        {
            return isSeen(this.whole) ? null : this.limbs();
        }
    }

    private final Map<Form, Shown> forms = new IdentityHashMap<>();

    /** @return how much a modifier has each limb chosen, by its target id, above 0: the stored ones, the keyed ones and the ones a rule brings in */
    public static Map<String, Float> chosen(Modifier modifier, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        String id = modifier.instanceId.get();
        Set<String> targets = modifier.targetFilter.targets.get();
        Set<String> candidates = new HashSet<>(ModifierTargetWeights.collectCandidatePaths(targets, maps, id));
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        if (overrides != null)
        {
            candidates.addAll(overrides.setMembers(id, ModifierTargetWeights.TARGETS_PARAM));
        }

        Map<String, Float> chosen = new HashMap<>();

        for (String limb : candidates)
        {
            float weight = ModifierTargetWeights.resolve(context, maps, id, limb, tick, targets);

            if (weight > 0F)
            {
                chosen.put(limb, weight);
            }
        }

        return chosen;
    }

    /** @return the same with every bone that hangs from a chosen one, as chosen as the most of the ones it hangs from */
    public static Map<String, Float> whole(Form root, Map<String, Float> chosen, Bones bones)
    {
        Map<String, Float> whole = new HashMap<>(chosen);

        spread(root, "", chosen, bones, whole);

        return whole;
    }

    private static void spread(Form form, String prefix, Map<String, Float> chosen, Bones bones, Map<String, Float> out)
    {
        for (String bone : bones.of(form).keySet())
        {
            for (String above = bones.above(form, bone); above != null; above = bones.above(form, above))
            {
                Float weight = chosen.get(prefix + LimbTarget.boneId(above));

                if (weight != null)
                {
                    out.merge(prefix + LimbTarget.boneId(bone), weight, Math::max);
                }
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                spread(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), chosen, bones, out);
            }
        }
    }

    /** @return the chosen limbs, by target id, that hang from no other chosen one */
    public static Set<String> outermost(Form root, Set<String> chosen, Bones bones)
    {
        Set<String> outermost = new HashSet<>();

        collectOutermost(root, "", chosen, bones, outermost);

        return outermost;
    }

    private static void collectOutermost(Form form, String prefix, Set<String> chosen, Bones bones, Set<String> out)
    {
        if (chosen.contains(prefix + LimbTarget.SELF_SEGMENT))
        {
            out.add(prefix + LimbTarget.SELF_SEGMENT);

            return;
        }

        for (String bone : bones.of(form).keySet())
        {
            if (chosen.contains(prefix + LimbTarget.boneId(bone)) && !isBrought(form, prefix, bones.above(form, bone), chosen, bones))
            {
                out.add(prefix + LimbTarget.boneId(bone));
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null && !isBrought(form, prefix, part.bone.get(), chosen, bones))
            {
                collectOutermost(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), chosen, bones, out);
            }
        }
    }

    /** Whether a bone, or one it hangs from, is chosen. */
    private static boolean isBrought(Form form, String prefix, String bone, Set<String> chosen, Bones bones)
    {
        for (String at = bone; at != null; at = bones.above(form, at))
        {
            if (chosen.contains(prefix + LimbTarget.boneId(at)))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * @param root   the form of the actor
     * @param copied the one that is copied, which can be one of its body parts
     * @param reach  what is shown of it, or {@code null} for everything
     * @param left   how much of that is left
     * @return the same one when nothing is lost
     */
    public static CopyReach moved(Form root, Form copied, CopyReach reach, Bones bones, Part left)
    {
        CopyReach moved = new CopyReach();

        return moved.collect(root, root == copied, copied, reach, bones, left) ? moved : reach;
    }

    /** @param chosen by target id, from the root ({@link #chosen}) */
    public CopyReach(Form root, Map<String, Float> chosen, Bones bones)
    {
        this(root, chosen, bones, null);
    }

    /** @param alone a form that does not bring along what hangs from it, or {@code null} for none */
    public CopyReach(Form root, Map<String, Float> chosen, Bones bones, Form alone)
    {
        this.collect(root, "", 0F, chosen, bones, alone);
    }

    private CopyReach()
    {}

    /** @return whether something is lost */
    private boolean collect(Form form, boolean inside, Form copied, CopyReach reach, Bones bones, Part left)
    {
        Shown before = reach == null ? new Shown(1F, false, Map.of(), bones.fades(form)) : reach.of(form);

        if (before == null)
        {
            return false;
        }

        Shown shown = inside ? left(form, before, bones, left) : before;
        boolean lost = shown != before;
        boolean any = !shown.isHidden();

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                lost |= this.collect(part.getForm(), inside || part.getForm() == copied, copied, reach, bones, left);
                any |= this.forms.containsKey(part.getForm());
            }
        }

        if (any)
        {
            this.forms.put(form, shown);
        }

        return lost;
    }

    private static Shown left(Form form, Shown before, Bones bones, Part left)
    {
        Map<String, String> owners = before.isHidden() ? Map.of() : bones.of(form);

        if (owners.isEmpty())
        {
            float part = before.isHidden() ? 1F : left.of(form, PieceReach.FORM);

            return part >= 1F ? before : new Shown(before.whole() * part, before.self(), before.bones(), before.fades());
        }

        Map<String, Float> parts = new HashMap<>();
        Map<String, Float> weights = new HashMap<>();
        float most = 0F;
        boolean lost = false;

        for (Map.Entry<String, String> entry : owners.entrySet())
        {
            float had = Math.max(before.whole(), before.bones().getOrDefault(entry.getKey(), 0F));
            /* An empty owner is the name of the form too */
            float part = had > 0F ? parts.computeIfAbsent(entry.getValue(), (owner) -> left.of(form, owner)) : 1F;

            weights.put(entry.getKey(), had * part);
            most = Math.max(most, had * part);
            lost |= part < 1F;
        }

        if (!lost)
        {
            return before;
        }

        if (before.whole() > 0F)
        {
            weights.put(PieceReach.FORM, before.whole() * parts.computeIfAbsent(PieceReach.FORM, (bone) -> left.of(form, bone)));
        }

        return new Shown(0F, false, Collections.unmodifiableMap(weights), before.fades(), before.fades() ? 1F : most);
    }

    /**
     * @param brought how much of the form comes along with what it hangs from
     * @return whether something is shown of it or of what hangs from it
     */
    private boolean collect(Form form, String prefix, float brought, Map<String, Float> chosen, Bones bones, Form alone)
    {
        float own = chosen.getOrDefault(prefix + LimbTarget.SELF_SEGMENT, 0F);
        float whole = Math.max(brought, own);
        Map<String, Float> weights = new HashMap<>();

        if (whole < 1F)
        {
            bones.of(form).forEach((bone, owner) -> weights.put(bone, owner.isEmpty() ? 0F : chosen.getOrDefault(prefix + LimbTarget.boneId(owner), 0F)));
        }

        Shown shown = new Shown(whole, own > HIDDEN, Collections.unmodifiableMap(weights), bones.fades(form));
        boolean any = !shown.isHidden();

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                float brings = weights.getOrDefault(part.bone.get(), 0F) > HIDDEN ? 1F : form == alone ? 0F : whole;

                any |= this.collect(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), brings, chosen, bones, alone);
            }
        }

        if (any)
        {
            this.forms.put(form, shown);
        }

        return any;
    }

    /** Whether there is nothing to draw. */
    public boolean isEmpty()
    {
        return this.forms.isEmpty();
    }

    /** @return what is shown of a form, or {@code null} when neither it nor anything that hangs from it is */
    public Shown of(Form form)
    {
        return this.forms.get(form);
    }

    /** @return the forms that are drawn, or that hold one that is */
    public Map<Form, Shown> forms()
    {
        return Collections.unmodifiableMap(this.forms);
    }
}
