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
 * <p>The Form scope acts on the form that owns the modifier. A body part has nothing of it here, as it goes along with that form and is not a piece of
 * its own (see {@link Piece#bodyParts}). One that was chosen by itself, or a limb of it, is.</p>
 *
 * @param form      the weight of the Form scope
 * @param self      the weight of the base transform of the form, chosen as a limb
 * @param limbs     the weight of each chosen bone, by its name
 * @param separate  whether each bone that is reached is a piece of its own. The whole form is always one
 * @param bodyParts whether the Form scope takes the body parts of the form along
 */
public record PieceReach(float form, float self, Map<String, Float> limbs, boolean separate, boolean bodyParts)
{
    /** The name, among the bones, of what the form has outside of them: all of a form without bones, and the body parts that hang from none. */
    public static final String FORM = "";

    private static final String BONE = LimbTarget.LIMB_SEGMENT + "/";

    /**
     * @param bones     the bones of the piece ({@link #FORM} among them when it is the whole form)
     * @param weight    how much the modifier acts on it, above 0 and up to 1
     * @param bodyParts whether the body parts that hang from those bones go along
     */
    public record Piece(List<String> bones, float weight, boolean bodyParts)
    {}

    /**
     * @param prefix the body-part chain from the owner of the stack to the form being drawn ({@code ""} when the stack is the form's own)
     */
    public static PieceReach of(Modifier modifier, ModifierEnv env, String prefix, boolean separate)
    {
        float form = prefix.isEmpty() ? acting(PoseReach.SCOPES.form(modifier, env)) : 0F;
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

        return new PieceReach(form, self, limbs, separate, modifier.targetFilter.includeBodyParts.get());
    }

    private static float acting(float weight)
    {
        return weight > ModifierScopeWeights.applyEpsilon() ? weight : 0F;
    }

    private static List<String> whole(Collection<String> bones)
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

    public boolean isNone()
    {
        return this.form <= 0F && this.self <= 0F && this.limbs.isEmpty();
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
            pieces.add(new Piece(whole(bones), this.form, this.bodyParts));
        }

        /* Every bone hangs from the base transform, so the ones that are chosen too join it, as a limb chosen inside another does */
        if (this.self > 0F)
        {
            pieces.add(new Piece(whole(bones), this.self, true));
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
                pieces.add(new Piece(List.of(bone), this.limbs.get(chosen), true));
            }
            else
            {
                byRoot.computeIfAbsent(chosen, (key) -> new ArrayList<>()).add(bone);
            }
        }

        byRoot.forEach((root, list) -> pieces.add(new Piece(List.copyOf(list), this.limbs.get(root), true)));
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
