package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * What of the form being drawn is reached by a modifier that takes several bones as one thing, and how much: the form, or a chosen limb with
 * everything that hangs from it, so a chosen arm takes its forearm along. Next to {@link LimbReach} (which bones) and {@link PoseReach} (transforms).
 *
 * <p>In the Form scope the form that owns the modifier and each of its body parts are a piece each: one that is much bigger than the form (a tree in the
 * hands of a player) would drag it along. What hangs from a chosen limb goes with it.</p>
 *
 * @param form     the weight of the Form scope
 * @param self     the weight of the base transform of the form, chosen as a limb
 * @param limbs    the weight of each chosen bone, by its name
 * @param separate whether each bone that is reached is a piece of its own, and what hangs from it too. The whole form is always one
 */
public record PieceReach(float form, float self, Map<String, Float> limbs, boolean separate)
{
    /** The name, among the bones, of what the form has outside of them: all of a form without bones, and the body parts that hang from none. */
    public static final String FORM = "";

    private static final String BONE = LimbTarget.LIMB_SEGMENT + "/";

    /** What a piece does with the body parts that hang from its bones. */
    public enum BodyParts
    {
        /** They are part of it. */
        ALONG,
        /** The modifier acts on them too, each one as a piece of its own. */
        APART,
        /** Nothing: whether the modifier reaches them is asked for each one of them. */
        OUT
    }

    /**
     * @param limb   the chosen limb that brings it in: a bone, {@link LimbTarget#SELF_SEGMENT} for the base transform, or {@link #FORM} in the Form scope
     * @param bones  the bones of the piece ({@link #FORM} among them when it is the whole form)
     * @param weight how much the modifier acts on it, above 0 and up to 1
     */
    public record Piece(String limb, List<String> bones, float weight, BodyParts bodyParts)
    {
        /** The same with the body parts along with it. */
        public Piece along()
        {
            return new Piece(this.limb, this.bones, this.weight, BodyParts.ALONG);
        }
    }

    /**
     * @param prefix the body-part chain from the owner of the stack to the form being drawn ({@code ""} when the stack is the form's own)
     */
    public static PieceReach of(Modifier modifier, ModifierEnv env, String prefix, boolean separate)
    {
        /* The body parts of a framebuffer are drawn in its image, and that is what moves */
        boolean reached = prefix.isEmpty() || modifier.targetFilter.includeBodyParts.get() && !env.framebufferBoundary();
        float form = reached ? acting(PoseReach.SCOPES.form(modifier, env)) : 0F;
        float limb = acting(PoseReach.SCOPES.limb(modifier, env));
        float self = 0F;
        Map<String, Float> limbs = new HashMap<>();

        if (limb > 0F)
        {
            for (Map.Entry<String, Float> entry : LimbReach.weights(modifier, env, prefix).entrySet())
            {
                float weight = acting(limb * entry.getValue());

                if (entry.getKey().equals(LimbTarget.SELF_SEGMENT))
                {
                    self = weight;
                }
                else if (weight > 0F)
                {
                    limbs.put(entry.getKey().substring(BONE.length()), weight);
                }
            }
        }

        return new PieceReach(form, self, limbs, separate);
    }

    /** The reach over the whole of a form, as a limb: what hangs from it goes along. */
    public static PieceReach whole(float weight)
    {
        return new PieceReach(0F, weight, Map.of(), false);
    }

    private static float acting(float weight)
    {
        return weight > ModifierScopeWeights.applyEpsilon() ? weight : 0F;
    }

    private static List<String> all(Collection<String> bones)
    {
        List<String> whole = new ArrayList<>(bones.size() + 1);

        whole.add(FORM);
        whole.addAll(bones);

        return List.copyOf(whole);
    }

    public PieceReach
    {
        limbs = Map.copyOf(limbs);
    }

    /**
     * The same with the body parts that are included going along with the form as one thing: each one moved by itself, they would come off it.
     *
     * @param bodyPart whether it is the reach on one of those body parts, and not on the form of the owner of the stack
     */
    public PieceReach together(Modifier modifier, boolean bodyPart)
    {
        if (this.form <= 0F || !modifier.targetFilter.includeBodyParts.get())
        {
            return this;
        }

        return new PieceReach(0F, bodyPart ? this.self : Math.max(this.self, this.form), this.limbs, false);
    }

    public boolean isNone()
    {
        return this.form <= 0F && this.self <= 0F && this.limbs.isEmpty();
    }

    /** The same without what was chosen in the Limb scope. */
    public PieceReach formOnly()
    {
        return new PieceReach(this.form, 0F, Map.of(), this.separate);
    }

    /**
     * @param bones  the bones of the form; empty for a form without them
     * @param parent the bone a bone hangs from; an empty text or {@code null} for none
     * @return the pieces: the one of the Form scope, then the ones of the Limb scope, where a bone is in one at most. Both are there while the scope goes
     *         from one to the other
     */
    public List<Piece> pieces(Collection<String> bones, UnaryOperator<String> parent)
    {
        List<Piece> pieces = new ArrayList<>();

        if (this.form > 0F)
        {
            pieces.add(new Piece(FORM, all(bones), this.form, BodyParts.OUT));
        }

        /* Every bone hangs from the base transform, so the ones that are chosen too join it, as a limb chosen inside another does */
        if (this.self > 0F)
        {
            pieces.add(new Piece(LimbTarget.SELF_SEGMENT, all(bones), this.self, BodyParts.ALONG));
        }
        else if (!this.limbs.isEmpty())
        {
            this.addLimbs(bones, parent, pieces);
        }

        return pieces;
    }

    private void addLimbs(Collection<String> bones, UnaryOperator<String> parent, List<Piece> pieces)
    {
        Map<String, List<String>> byRoot = new LinkedHashMap<>();

        for (String bone : bones)
        {
            String chosen = this.chosen(bone, parent);

            if (chosen == null)
            {
                continue;
            }

            if (this.separate)
            {
                pieces.add(new Piece(chosen, List.of(bone), this.limbs.get(chosen), BodyParts.APART));
            }
            else
            {
                byRoot.computeIfAbsent(chosen, (key) -> new ArrayList<>()).add(bone);
            }
        }

        byRoot.forEach((root, list) -> pieces.add(new Piece(root, List.copyOf(list), this.limbs.get(root), BodyParts.ALONG)));
    }

    /**
     * @return the chosen bone that brings a bone in (itself, or one it hangs from), or {@code null} when none does: the furthest up, as a limb chosen
     *         inside another joins it, or the nearest when each bone goes apart
     */
    private String chosen(String bone, UnaryOperator<String> parent)
    {
        String chosen = null;

        for (String at = bone; at != null && !at.isEmpty(); at = parent.apply(at))
        {
            if (this.limbs.containsKey(at))
            {
                chosen = at;

                if (this.separate)
                {
                    break;
                }
            }
        }

        return chosen;
    }
}
