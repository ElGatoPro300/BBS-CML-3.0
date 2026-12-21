package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.ParticleStreamForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/**
 * Moves or copies a part of a Particle stream or of a Particle group to another form of the film, or to a new one: stream to stream,
 * stream to group, group to group and group to stream. A part keeps the place and the film tick it plays at, and the whole thing is one
 * change of the film, so it is one step of undo.
 */
public final class ParticleTransfer
{
    /**
     * Where a part goes.
     *
     * @param replay the replay that holds the form, or {@code null} for a new one
     * @param stream whether the form is a Particle stream (or a Particle group when not)
     */
    public record Destination(Replay replay, boolean stream)
    {}

    /**
     * What a transfer did.
     *
     * @param moved  how many events or emitters went
     * @param stayed how many events stayed in the source because their tick would be before 0
     * @param rough  how many emitters were read as the nearest packet, for a group that went to a stream
     */
    public record Outcome(int moved, int stayed, int rough)
    {}

    private ParticleTransfer()
    {}

    /** @return the forms a part may go to: the stream and group forms at the root of the other replays of the film */
    public static List<Destination> destinations(Film film, Form source)
    {
        Replay own = ParticleStreamConversion.replayOf(film, source);
        List<Destination> found = new ArrayList<>();

        for (Replay replay : film.replays.getList())
        {
            if (replay != own && replay.form.get() instanceof ParticleStreamForm)
            {
                found.add(new Destination(replay, true));
            }
            else if (replay != own && replay.form.get() instanceof ParticleGroupForm)
            {
                found.add(new Destination(replay, false));
            }
        }

        return found;
    }

    /** @return whether the two replays differ in more than a position (a turn, or a position that moves), so only tick 0 is used */
    public static boolean differs(Film film, Form source, Destination destination)
    {
        Replay own = ParticleStreamConversion.replayOf(film, source);

        return destination.replay() != null && own != null && (rotated(own) || rotated(destination.replay()));
    }

    private static boolean rotated(Replay replay)
    {
        return !replay.keyframes.yaw.isEmpty() || !replay.keyframes.pitch.isEmpty() || !replay.keyframes.headYaw.isEmpty() || !replay.keyframes.bodyYaw.isEmpty()
            || replay.keyframes.x.getKeyframes().size() > 1 || replay.keyframes.y.getKeyframes().size() > 1 || replay.keyframes.z.getKeyframes().size() > 1;
    }

    private static double[] position(Replay replay)
    {
        return new double[] {replay.keyframes.x.interpolate(0F), replay.keyframes.y.interpolate(0F), replay.keyframes.z.interpolate(0F)};
    }

    /** A new, empty form in a new replay at the place of the source. */
    /**
     * Changes the replays of the film and lists them again, as one step of undo: the new replay, what goes into it and what leaves the
     * source, and whatever the editor adds to the new replay when it lists it, are not steps of their own.
     */
    private static void edit(Film film, Consumer<Replays> change)
    {
        UIFilmUndoHandler undo = Films.undoHandlerOf(film);
        boolean step = undo != null && !undo.isTaking();

        if (step)
        {
            undo.beginTake(film);
        }

        try
        {
            BaseValue.edit(film.replays, change);
            MobCaptureRecorder.refreshFilmUi(film);
        }
        finally
        {
            if (step)
            {
                /* The step closes on the next turn of the game, once the list of the replays has been made again */
                MinecraftClient.getInstance().send(() -> undo.endTake(film));
            }
        }
    }

    private static Replay made(Film film, Replay source, boolean stream)
    {
        Replay replay = film.replays.addReplay();
        double[] at = position(source);

        replay.form.set(stream ? new ParticleStreamForm() : new ParticleGroupForm());
        replay.label.set((stream ? UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_STREAM_LABEL : UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLES_LABEL).get());
        replay.keyframes.x.insert(0F, at[0]);
        replay.keyframes.y.insert(0F, at[1]);
        replay.keyframes.z.insert(0F, at[2]);

        return replay;
    }

    /**
     * Sends a part of a stream somewhere.
     *
     * @param chosen the events of the stream that are the part
     * @return what was done, or {@code null} when the source is in no replay of the film
     */
    public static Outcome fromStream(Film film, ParticleStreamForm source, ParticleStream stream, IntPredicate chosen, Destination destination, boolean remove)
    {
        Replay from = ParticleStreamConversion.replayOf(film, source);

        if (from == null)
        {
            return null;
        }

        Set<String> types = ParticleTypeFilter.parse(source.types.get());
        IntPredicate plays = (index) -> chosen.test(index)
            && ParticleStreamBridge.plays(stream, index, (particle) -> ParticleTypeFilter.accepts(types, particle), source.from.get(), source.to.get());
        Outcome[] outcome = {new Outcome(0, 0, 0)};

        edit(film, (replays) ->
        {
            Replay to = destination.replay() != null ? destination.replay() : made(film, from, destination.stream());
            double[] a = position(from);
            double[] b = position(to);

            if (to.form.get() instanceof ParticleStreamForm target)
            {
                ParticleStreamMerge.Result result = ParticleStreamMerge.transfer(stream, plays, ParticleStream.parse(target.events.get()),
                    source.shift.get() - target.shift.get(), (float) (a[0] - b[0]), (float) (a[1] - b[1]), (float) (a[2] - b[2]), remove);

                target.events.set(result.merged().toText());
                widen(target, result.merged(), stream, result.taken());

                if (remove && result.moved() > 0)
                {
                    source.events.set(result.rest().toText());
                }

                outcome[0] = new Outcome(result.moved(), result.stayed(), 0);
            }
            else if (to.form.get() instanceof ParticleGroupForm target)
            {
                ParticleStreamBridge.Plan plan = ParticleStreamConversion.preview(stream, source, chosen);

                if (plan.emitters().isEmpty())
                {
                    return;
                }

                /* The emitters are written relative to the replay they go to, so they play where the stream played them */
                PacketGroupReplay.writeInto(to, target, plan.emitters(), new double[] {b[0] - a[0], b[1] - a[1], b[2] - a[2]});

                if (remove && plan.refused() == 0)
                {
                    int shift = source.shift.get();

                    source.events.set(stream.without((index) -> plays.test(index) && stream.get(index).tick() + shift >= 0).toText());
                }

                outcome[0] = new Outcome(plan.emitters().size(), 0, 0);
            }
        });

        return outcome[0];
    }

    /** Makes what moved play in a stream that had a type list or a range: the types are added and the range is widened. */
    private static void widen(ParticleStreamForm target, ParticleStream merged, ParticleStream source, boolean[] taken)
    {
        Set<String> types = ParticleTypeFilter.parse(target.types.get());

        if (!types.isEmpty())
        {
            Set<String> all = new LinkedHashSet<>(types);

            for (int i = 0; i < taken.length; i++)
            {
                if (taken[i])
                {
                    all.add(source.kinds().get(source.get(i).kind()).particle());
                }
            }

            target.types.set(String.join(", ", all));
        }

        if (target.from.get() > merged.firstTick())
        {
            target.from.set(merged.firstTick());
        }

        if (target.to.get() > 0 && target.to.get() < merged.lastTick())
        {
            target.to.set(merged.lastTick());
        }
    }

    /**
     * Sends emitters of a group somewhere.
     *
     * @return what was done, or {@code null} when the source is in no replay of the film
     */
    public static Outcome fromGroup(Film film, ParticleGroupForm source, List<ParticleEmitterEntry> entries, Destination destination, boolean remove)
    {
        Replay from = ParticleStreamConversion.replayOf(film, source);

        if (from == null || entries.isEmpty())
        {
            return from == null ? null : new Outcome(0, 0, 0);
        }

        String path = FormUtils.getPath(source);
        String prefix = path.isEmpty() ? "" : path + "/";
        Outcome[] outcome = {new Outcome(0, 0, 0)};

        edit(film, (replays) ->
        {
            Replay to = destination.replay() != null ? destination.replay() : made(film, from, destination.stream());
            double[] a = position(from);
            double[] b = position(to);

            if (to.form.get() instanceof ParticleGroupForm target)
            {
                for (ParticleEmitterEntry entry : entries)
                {
                    copyEmitter(from, prefix, entry, to, target, a, b);
                }

                outcome[0] = new Outcome(entries.size(), 0, 0);
            }
            else if (to.form.get() instanceof ParticleStreamForm target)
            {
                ParticleGroupStreams.Result result = ParticleGroupConversion.events(film, from, prefix, entries);
                ParticleStreamMerge.Result merged = ParticleStreamMerge.transfer(result.stream(), (index) -> true, ParticleStream.parse(target.events.get()),
                    -target.shift.get(), (float) (a[0] - b[0]), (float) (a[1] - b[1]), (float) (a[2] - b[2]), false);

                target.events.set(merged.merged().toText());
                widen(target, merged.merged(), result.stream(), merged.taken());
                outcome[0] = new Outcome(merged.moved(), merged.stayed(), result.approximate());
            }

            if (remove && outcome[0].moved() > 0)
            {
                for (ParticleEmitterEntry entry : entries)
                {
                    removeEmitter(from, prefix, source, entry);
                }
            }
        });

        return outcome[0];
    }

    /** Copies an emitter into another group with a new id: its values, and every track of it that has keys, moved by the difference of places. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void copyEmitter(Replay from, String prefix, ParticleEmitterEntry entry, Replay to, ParticleGroupForm target, double[] a, double[] b)
    {
        ParticleEmitterEntry made = target.emitters.duplicate(entry);
        double[] delta = {a[0] - b[0], a[1] - b[1], a[2] - b[2]};

        made.offsetX.set(made.offsetX.get() + (float) delta[0]);
        made.offsetY.set(made.offsetY.get() + (float) delta[1]);
        made.offsetZ.set(made.offsetZ.get() + (float) delta[2]);

        for (BaseValue value : entry.getAll())
        {
            KeyframeChannel channel = from.properties.properties.get(prefix + "emitters/" + entry.getId() + "/" + value.getId());

            if (channel == null || channel.isEmpty())
            {
                continue;
            }

            KeyframeChannel copy = to.properties.getOrCreate(target, "emitters/" + made.getId() + "/" + value.getId());

            if (copy == null)
            {
                continue;
            }

            copy.copyKeyframes(channel);

            int axis = value.getId().equals("offset_x") ? 0 : value.getId().equals("offset_y") ? 1 : value.getId().equals("offset_z") ? 2 : -1;

            if (axis >= 0)
            {
                for (Object keyframe : copy.getKeyframes())
                {
                    Keyframe key = (Keyframe) keyframe;

                    key.setValue(((Number) key.getValue()).floatValue() + (float) delta[axis]);
                }
            }
        }
    }

    /** Takes an emitter out of its group, with every track of it. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void removeEmitter(Replay from, String prefix, ParticleGroupForm source, ParticleEmitterEntry entry)
    {
        for (BaseValue value : entry.getAll())
        {
            String id = prefix + "emitters/" + entry.getId() + "/" + value.getId();
            KeyframeChannel channel = from.properties.properties.remove(id);

            if (channel != null)
            {
                from.properties.remove(channel);
            }
        }

        source.emitters.removeEntry(entry);
    }
}
