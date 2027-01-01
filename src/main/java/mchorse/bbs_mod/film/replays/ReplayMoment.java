package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.film.variables.VariableTrack;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** A moment of a film, for another film that starts from it: every track has only the value it had then. */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class ReplayMoment
{
    private ReplayMoment()
    {}

    /**
     * @param cursor the tick of the film
     * @return a replay that stands as the source does then, in the same groups, and that the other ones know by the same id
     */
    public static Replay copy(Replay source, int cursor)
    {
        Replay copy = new Replay(source.getId());
        /* One that goes on and on is somewhere in its loop */
        int tick = source.getTick(cursor);

        copy.form.set(FormUtils.copy(source.form.get()));
        copy.uid.set(source.uid.get());
        copy.enabled.set(source.enabled.get());
        copy.label.set(source.label.get());
        copy.isGroup.set(source.isGroup.get());
        copy.group.set(source.group.get());
        copy.groupColor.set(source.groupColor.get());

        for (KeyframeChannel channel : source.keyframes.getChannels())
        {
            copyValue(channel, (KeyframeChannel) copy.keyframes.get(channel.getId()), tick);
        }

        for (KeyframeChannel channel : source.properties.properties.values())
        {
            if (!channel.isEmpty())
            {
                copyValue(channel, copy.properties.registerChannel(channel.getId(), channel.getFactory()), tick);
            }
        }

        copy.contextModifiers.fromData(source.contextModifiers.toData());
        copy.contextFolders.fromData(source.contextFolders.toData());
        copyModifiers(source.modifierKeyframes, copy.modifierKeyframes, tick);
        copyVariables(source.localVariables, copy.localVariables, tick);

        return copy;
    }

    /** What an expression gave is a value too: in another film it would go on from another time. */
    private static void copyModifiers(ModifierKeyframeMaps from, ModifierKeyframeMaps to, int tick)
    {
        from.forEachPath((path) ->
        {
            KeyframeChannel channel = from.get(path);

            if (channel != null && !channel.isEmpty() && !from.hasExpression(path))
            {
                copyValue(channel, to.getOrCreate(path, channel.getFactory()), tick);
            }
        });

        for (String path : from.expressionPaths())
        {
            KeyframeChannel channel = to.getOrCreate(path, KeyframeFactories.FLOAT);

            channel.insert(0F, (float) from.evaluateExpression(from.getExpression(path), tick));
        }
    }

    /** The formulas of the modifiers read them by their name. */
    public static void copyVariables(VariableTracks from, VariableTracks to, int tick)
    {
        to.fromData(from.toData());
        to.groups.fromData(from.groups.toData());

        for (VariableTrack track : to.getList())
        {
            KeyframeChannel channel = track.getChannel();
            KeyframeSegment segment = channel.isEmpty() ? null : channel.find(tick);

            if (segment != null)
            {
                Object value = segment.createInterpolated();

                channel.removeAll();
                channel.insert(0F, value);
            }
        }
    }

    private static void copyValue(KeyframeChannel from, KeyframeChannel to, int tick)
    {
        KeyframeSegment segment = to == null || from.isEmpty() ? null : from.find(tick);

        if (segment != null)
        {
            to.insert(0F, segment.createInterpolated());
        }
    }
}
