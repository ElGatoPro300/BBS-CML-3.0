package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

/**
 * Applies the keyed properties and poses of a form (a replay of a film, an animation state) at the time the Step Interpolation
 * modifiers of the stack say: the Pose and Properties groups, the bindings on a property or on a bone, the chosen bones of the
 * Limb scope and the components of a property. Without a Step in the stack it is the plain {@code applyProperties}.
 */
public final class StepProperties
{
    private StepProperties()
    {}

    /**
     * @param source the form the stack and the stable paths belong to (the form the replay plays, or the live form)
     * @param stack  the modifiers in the order they run
     */
    public static void apply(FormProperties properties, Form form, Form source, List<Modifier> stack, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, float blend)
    {
        if (!StepTimeline.hasStep(stack))
        {
            properties.applyProperties(form, tick, blend);

            return;
        }

        boolean paths = StepTimeline.hasPropertyBinding(stack);

        properties.applyProperties(form, tick, blend, new FormProperties.ChannelTick()
        {
            @Override
            public boolean perComponent()
            {
                return paths;
            }

            @Override
            public float ofComponent(KeyframeChannel channel, String componentId, float at)
            {
                return StepTimeline.propertyComponentTime(stack, context, maps, FormPropertyPaths.toStable(source, channel.getId()), componentId, StepTimeline.isTransformChannel(channel), at);
            }

            @Override
            public float of(KeyframeChannel channel, boolean pose, float at)
            {
                String stable = null;
                PerLimbService.PoseBonePath bonePath = PerLimbService.parsePoseBonePath(channel.getId());
                String propertyKey = bonePath != null ? bonePath.propertyKey() : channel.getId();
                String bone = bonePath == null ? null : bonePath.bone();

                /* The pose of a nested body part is placed by the persistent ids of its chain, as the limbs of the Limb scope are written */
                String stableKey = propertyKey.contains("/") ? FormPropertyPaths.toStable(source, propertyKey) : propertyKey;
                String prefix = StepTimeline.limbPrefix(stableKey);

                if (paths)
                {
                    stable = stableKey;
                }

                if (StepTimeline.isTransformChannel(channel))
                {
                    return StepTimeline.transformTime(stack, context, maps, paths ? stableKey : null, at);
                }

                return StepTimeline.propertyTime(stack, null, context, maps, pose, prefix, stable, bone, at);
            }
        });
    }
}
