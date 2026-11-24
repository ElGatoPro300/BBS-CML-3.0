package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/**
 * An additive layer on the pose of a form, as keyed tracks: one per bone and one for the whole pose (see
 * {@link OverlayPoseTracks}). It holds no value of its own; the keys live in the keyframe maps of the host.
 */
public class OverlayPoseModifier extends Modifier implements IPoseModifier
{
    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        OverlayPoseApplier.apply(this, target, env);
    }

    @Override
    public Link getType()
    {
        return OverlayPoseModifierType.ID;
    }
}
