package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.TransformKeyframeFactory;

/**
 * Applies the keyed properties and poses of a form (a replay of a film, an animation state) at the time the modifiers of the stack that change
 * it say ({@link ModifierTimeline}): each property, transform, bone of a pose and component of a property at its own. Without any it is the
 * plain {@code applyProperties}.
 */
public final class StepProperties
{
    private StepProperties()
    {}

    /** Whether a channel of the properties of a form is a transform track of the form (not a bone of a pose). */
    public static boolean isTransformChannel(KeyframeChannel<?> channel)
    {
        return channel.getFactory() instanceof TransformKeyframeFactory && !PerLimbService.isPoseBoneChannel(channel.getId());
    }

    /** @param source the form the timeline and the stable paths belong to (the form the replay plays, or the live form) */
    public static void apply(FormProperties properties, Form form, Form source, ModifierTimeline timeline, float tick, float blend)
    {
        if (timeline.isEmpty())
        {
            properties.applyProperties(form, tick, blend);

            return;
        }

        boolean paths = timeline.coversSingleProperties();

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
                String path = FormPropertyPaths.toStable(source, channel.getId());
                String limbs = limbsOf(path);

                return timeline.timeOf(isTransformChannel(channel) ? TimeTarget.transform(path, componentId, limbs) : TimeTarget.property(path, componentId, limbs), at);
            }

            @Override
            public float of(KeyframeChannel channel, boolean pose, float at)
            {
                PerLimbService.PoseBonePath bonePath = PerLimbService.parsePoseBonePath(channel.getId());
                String propertyKey = bonePath != null ? bonePath.propertyKey() : channel.getId();
                /* The pose of a nested body part is placed by the persistent ids of its chain, as the limbs of the Limb scope are written */
                String stable = propertyKey.contains("/") ? FormPropertyPaths.toStable(source, propertyKey) : propertyKey;
                String path = paths ? stable : null;
                String limbs = limbsOf(stable);

                if (isTransformChannel(channel))
                {
                    return timeline.timeOf(TimeTarget.transform(path, null, limbs), at);
                }

                return timeline.timeOf(pose ? TimeTarget.pose(path, limbs, bonePath == null ? null : bonePath.bone()) : TimeTarget.property(path, null, limbs), at);
            }
        });
    }

    /**
     * The chain of body parts the limbs of the Limb scope are written with, for the property at a stable path: the
     * persistent ids before the name of the property become {@code bp/<id>/} each ({@code a/b/pose} gives {@code bp/a/bp/b/}),
     * and a property of the form itself gives {@code ""}.
     */
    private static String limbsOf(String stablePath)
    {
        if (stablePath == null)
        {
            return null;
        }

        String[] segments = stablePath.split("/");
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < segments.length - 1; i++)
        {
            out.append(LimbTarget.BODY_PART_SEGMENT).append('/').append(segments[i]).append('/');
        }

        return out.toString();
    }
}
