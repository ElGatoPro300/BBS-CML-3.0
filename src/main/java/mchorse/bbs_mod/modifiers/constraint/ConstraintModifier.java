package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** What every constraint has: a target, and an influence, which is the envelope of the modifiers under another name. */
public abstract class ConstraintModifier extends Modifier implements IConstraintModifier
{
    public static final String TARGET_REPLAY = "target_replay";
    public static final String TARGET_MEMBER = "target_member";
    /** How far along the bone of the target, for the ones that go by its place. */
    public static final String ALONG = "along";

    /** The uid of the replay of the target, empty for one in the same form. */
    public final ValueString targetReplay = new ValueString(TARGET_REPLAY, "");
    /** The bone or the body part of the target, empty for the replay itself. In the same form it goes from the form the constraint is in ({@link ConstraintMember}). */
    public final ValueString targetMember = new ValueString(TARGET_MEMBER, "");

    protected ConstraintModifier()
    {
        this.add(this.targetReplay);
        this.add(this.targetMember);
    }

    @Override
    public void contributeConstraint(ConstraintSink sink, ModifierEnv env)
    {
        sink.contribute(
            this,
            this.getText(env.keyContext(), env.maps(), env.tick(), this.targetReplay),
            this.getText(env.keyContext(), env.maps(), env.tick(), this.targetMember),
            this.strengthAt(env),
            this.places(),
            this.goal(env)
        );
    }

    /** Whether it is on the form whose stack it is in, and not only on some of its limbs. */
    public boolean isOnForm()
    {
        return switch (this.targetFilter.getScope())
        {
            case FORM -> true;
            case LIMB -> this.targetFilter.targets.get().stream().map(LimbTarget::parse).anyMatch((limb) -> limb != null && limb.getChain().isEmpty() && limb.isSelf());
            default -> false;
        };
    }

    /** Whether its target has to be a path. */
    public boolean needsPath()
    {
        return true;
    }

    /** Whether it changes where the actor is. */
    protected abstract boolean places();

    /** What it does, with its parameters at the tick of the evaluation. */
    protected abstract ConstraintGoal goal(ModifierEnv env);

    /**
     * The constraint goes from a body part to the film, whose stack is the one of the root: a target in the same form is measured from there.
     *
     * @param owner where the body part is in the tree
     */
    public void moveToRoot(String owner, ModifierKeyframeMaps maps)
    {
        if (this.targetReplay.get().isEmpty() && !this.targetMember.get().isEmpty())
        {
            this.targetMember.set(rebase(owner, this.targetMember.get()));
        }

        KeyframeChannel<?> channel = maps == null ? null : maps.get(ModifierKeyframePaths.path(this.instanceId.get(), TARGET_MEMBER));

        if (channel == null)
        {
            return;
        }

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            boolean own = this.getText(ModifierKeyframeContext.FILM_REPLAY, maps, keyframe.getTick(), this.targetReplay).isEmpty();

            if (own && keyframe.getValue() instanceof String member && !member.isEmpty())
            {
                setText(keyframe, rebase(owner, member));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void setText(Keyframe<?> keyframe, String text)
    {
        ((Keyframe<String>) keyframe).setValue(text);
    }

    private static String rebase(String owner, String member)
    {
        String path = ConstraintMember.toRoot(owner, member);

        return path == null ? "" : path;
    }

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
