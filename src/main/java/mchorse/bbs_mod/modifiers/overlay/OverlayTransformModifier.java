package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.effects.IPoseModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An additive layer on the base transform of a form (Form scope) or of the forms and body parts of its tree (Limb scope),
 * on top of what they already do. The values are keyed parameters (see {@link OverlayTransformChannels}).
 */
public class OverlayTransformModifier extends Modifier implements IPoseModifier
{
    private final Map<String, ValueFloat> channels = new LinkedHashMap<>();

    public OverlayTransformModifier()
    {
        for (String id : OverlayTransformChannels.ALL)
        {
            ValueFloat value = new ValueFloat(id, OverlayTransformChannels.defaultOf(id));

            this.channels.put(id, value);
            this.add(value);
        }
    }

    /** The stored value of one channel ({@link OverlayTransformChannels#ALL}). */
    public ValueFloat channel(String id)
    {
        return this.channels.get(id);
    }

    @Override
    public void applyPose(PoseTarget target, ModifierEnv env)
    {
        OverlayTransformApplier.apply(this, target, env);
    }

    @Override
    public Link getType()
    {
        return OverlayTransformModifierType.ID;
    }
}
