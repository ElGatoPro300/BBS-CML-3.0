package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.core.ValueString;

/** What every constraint has: a target, and an influence, which is the envelope of the modifiers under another name. */
public abstract class ConstraintModifier extends Modifier implements IConstraintModifier
{
    public static final String TARGET_REPLAY = "target_replay";
    public static final String TARGET_MEMBER = "target_member";

    /** The uid of the replay of the target. */
    public final ValueString targetReplay = new ValueString(TARGET_REPLAY, "");
    /** The bone or the body part of the target, empty for the replay itself. */
    public final ValueString targetMember = new ValueString(TARGET_MEMBER, "");

    protected ConstraintModifier()
    {
        this.add(this.targetReplay);
        this.add(this.targetMember);
    }

    @Override
    public void contributeConstraint(ConstraintTable table, ModifierEnv env)
    {
        table.contribute(
            this,
            this.getText(env.keyContext(), env.maps(), env.tick(), this.targetReplay),
            this.getText(env.keyContext(), env.maps(), env.tick(), this.targetMember),
            this.strengthAt(env),
            this.places(),
            this.goal(env)
        );
    }

    /** Whether it changes where the actor is. */
    protected abstract boolean places();

    /** What it does, with its parameters at the tick of the evaluation. */
    protected abstract ConstraintGoal goal(ModifierEnv env);

    /**
     * A part of the target at a tick. It changes on the keyframe, and not halfway to it as the other texts: to go from a target to another
     * little by little, two constraints cross their influence.
     */
    public String getText(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, ValueString stored)
    {
        ModifierKeyframeResolver.StringBlend blend = ModifierParamResolver.resolveStringBlend(context, maps, this.instanceId.get(), stored.getId(), tick, stored.get());

        return blend.mix() >= 1F ? blend.to() : blend.from();
    }
}
