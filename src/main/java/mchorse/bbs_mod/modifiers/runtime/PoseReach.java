package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.Map;
import java.util.Set;

/**
 * How strong a modifier is on what a pose walk gives it: the form as a whole, its base transform, a body part and each bone. It joins the scope (Form
 * and Limb, each with its weight), the limbs that were chosen and the strength of the modifier ({@link Modifier#strengthAt}), so a pose modifier
 * keeps only its maths. The Form scope acts on the form that owns the modifier and not on the ones below it. Zero-UI.
 */
public final class PoseReach
{
    /** How much a modifier acts on the form and on its limbs, before its own strength. */
    public interface Weights
    {
        float form(Modifier modifier, ModifierEnv env);

        float limb(Modifier modifier, ModifierEnv env);
    }

    /** Receives a limb the modifier reaches, with its canonical path from the owner of the modifier. */
    @FunctionalInterface
    public interface LimbVisitor
    {
        void visit(Transform transform, String limbPath, float strength);
    }

    /** The weights of the two scopes. */
    public static final Weights SCOPES = new Weights()
    {
        @Override
        public float form(Modifier modifier, ModifierEnv env)
        {
            return ModifierScopeWeights.resolveForm(env.keyContext(), env.maps(), modifier.instanceId.get(), env.tick(), modifier.targetFilter);
        }

        @Override
        public float limb(Modifier modifier, ModifierEnv env)
        {
            return ModifierScopeWeights.resolveLimb(env.keyContext(), env.maps(), modifier.instanceId.get(), env.tick(), modifier.targetFilter);
        }
    };

    private final PoseTarget target;
    private final ModifierEnv env;
    private final String instanceId;
    private final Set<String> targets;
    private final float form;
    private final float limb;

    /** @return the reach of a modifier on a target, or {@code null} when it does nothing there */
    public static PoseReach of(Modifier modifier, PoseTarget target, ModifierEnv env)
    {
        return of(modifier, target, env, SCOPES);
    }

    public static PoseReach of(Modifier modifier, PoseTarget target, ModifierEnv env, Weights weights)
    {
        boolean owner = target.prefix().isEmpty();
        Set<String> targets = modifier.targetFilter.targets.get();

        /* Without keys no limb chosen below this form means nothing to do */
        if (!owner && env.maps() == null && !anyUnder(targets, target.prefix()))
        {
            return null;
        }

        float strength = modifier.strengthAt(env);

        if (strength <= 0F)
        {
            return null;
        }

        float form = owner ? weights.form(modifier, env) * strength : 0F;
        float limb = weights.limb(modifier, env) * strength;

        return acts(form) || acts(limb) ? new PoseReach(modifier, target, env, targets, form, limb) : null;
    }

    private static boolean acts(float strength)
    {
        return strength > ModifierScopeWeights.applyEpsilon();
    }

    private static boolean anyUnder(Set<String> targets, String prefix)
    {
        for (String target : targets)
        {
            if (target.startsWith(prefix))
            {
                return true;
            }
        }

        return false;
    }

    private PoseReach(Modifier modifier, PoseTarget target, ModifierEnv env, Set<String> targets, float form, float limb)
    {
        this.target = target;
        this.env = env;
        this.instanceId = modifier.instanceId.get();
        this.targets = targets;
        this.form = form;
        this.limb = limb;
    }

    /** The strength on the form as a whole (its transform); 0 when the Form scope does not act on it. */
    public float form()
    {
        return this.target.formTransform() != null && acts(this.form) ? this.form : 0F;
    }

    /** The strength on a limb of the Limb scope, by its canonical path; 0 when it does not act on it. */
    public float limb(String limbPath)
    {
        if (!acts(this.limb))
        {
            return 0F;
        }

        float strength = this.limb * ModifierTargetWeights.resolve(this.env.keyContext(), this.env.maps(), this.instanceId, limbPath, this.env.tick(), this.targets);

        return acts(strength) ? strength : 0F;
    }

    /** Both scopes together on a limb, at most 1, for a modifier that has something of its own for each limb. */
    public float any(String limbPath)
    {
        float strength = Math.min(1F, this.form + this.limb(limbPath));

        return acts(strength) ? strength : 0F;
    }

    /** Visits the base transform of the owner (its "self" limb) and the one of the body part, the ones the Limb scope reaches. */
    public void forEachTransform(LimbVisitor visitor)
    {
        if (this.target.prefix().isEmpty() && this.target.formTransform() != null)
        {
            this.visit(this.target.formTransform(), LimbTarget.SELF_SEGMENT, visitor);
        }

        if (this.target.isBodyPart())
        {
            this.visit(this.target.partTransform(), this.target.prefix() + LimbTarget.bodyPartSelfId(this.target.part().getUid()), visitor);
        }
    }

    /** Visits the bones of the pose the Limb scope reaches. */
    public void forEachBone(LimbVisitor visitor)
    {
        if (this.target.pose() == null || !acts(this.limb))
        {
            return;
        }

        for (Map.Entry<String, PoseTransform> entry : this.target.pose().transforms.entrySet())
        {
            this.visit(entry.getValue(), this.target.prefix() + LimbTarget.boneId(entry.getKey()), visitor);
        }
    }

    private void visit(Transform transform, String limbPath, LimbVisitor visitor)
    {
        float strength = this.limb(limbPath);

        if (strength > 0F)
        {
            visitor.visit(transform, limbPath, strength);
        }
    }
}
