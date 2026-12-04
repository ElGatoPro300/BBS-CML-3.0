package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.instances.IInstanceGenerator;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;

/**
 * What the modifiers that generate copies (a Trail, an Array) share: they are their own {@link CopyGenerator}, they copy the body
 * parts when the common {@code include_body_parts} option says so, and they read that option from the {@code propagate} key of the
 * data saved before it was common to every type.
 */
public abstract class GeneratorModifier extends Modifier implements IInstanceGenerator, CopyGenerator
{
    @Override
    public Modifier modifier()
    {
        return this;
    }

    @Override
    public boolean copiesBodyParts(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.targetFilter.includeBodyParts.get();
    }

    /** Data saved before the option was common to every type: its own key {@code propagate} is the common {@code include_body_parts}. */
    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data != null && data.isMap() && data.asMap().has("propagate"))
        {
            this.targetFilter.includeBodyParts.set(data.asMap().getBool("propagate"));
        }
    }
}
