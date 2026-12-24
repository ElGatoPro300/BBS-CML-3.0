package mchorse.bbs_mod.modifiers.motion;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;

/**
 * The motion of a form, put together from what is known of it and of everything it hangs from. Each part is looked at with its own time: under a Step
 * Interpolation the pose can be held while the actor moves all the time. Zero-UI.
 */
public final class FormMotion implements MotionSource
{
    /**
     * A form in the way from the actor down.
     *
     * @param bone   the bone of the form above it hangs from; not read for the first one
     * @param holds  what is held of it
     * @param places where it was drawn
     */
    public record Link(String bone, MotionHolds holds, MotionPast<FormPlace> places)
    {}

    /** A link with how it reaches back. */
    private static final class Reach
    {
        private final Link link;
        private final MotionTrack own;
        private final MotionTrack pose;

        private Reach(Link link, MotionTrack own, MotionTrack pose)
        {
            this.link = link;
            this.own = own;
            this.pose = pose;
        }
    }

    private final double now;
    private final double first;
    private final DoubleUnaryOperator actorHold;
    private final MotionPast<ActorPlace> actor;
    private final List<Link> links;

    /**
     * @param now       the moment that is drawn
     * @param first     the moment the past starts at: the start of a film, or the first one that is known
     * @param actorHold the time the actor is shown at when a Step holds it, or {@code null}
     * @param actor     where the actor was drawn
     * @param links     from the form of the actor to the one that is asked for; at least one
     */
    public FormMotion(double now, double first, DoubleUnaryOperator actorHold, MotionPast<ActorPlace> actor, List<Link> links)
    {
        this.now = now;
        this.first = first;
        this.actorHold = actorHold;
        this.actor = actor;
        this.links = List.copyOf(links);
    }

    /**
     * Adds the moments that have to be known to answer for a window.
     *
     * @param bones the bones of the last form, as some of them can be held at a time of their own
     */
    public void collect(double window, Collection<String> bones, Collection<Double> out)
    {
        MotionTrack.of(this.actorHold, this.now, window, this.first).collect(out);

        for (int i = 0; i < this.links.size(); i++)
        {
            Reach reach = this.reach(i, window);

            reach.own.collect(out);
            reach.pose.collect(out);
        }

        MotionHolds holds = this.links.get(this.links.size() - 1).holds();

        if (!holds.timeline().isEmpty())
        {
            for (String bone : bones)
            {
                this.track(holds.pose(bone), window).collect(out);
            }
        }
    }

    @Override
    public List<MotionSample> samples(float window)
    {
        MotionTrack actor = this.track(this.actorHold, window);
        List<Reach> reaches = new ArrayList<>();
        double span = actor.span();

        for (int i = 0; i < this.links.size(); i++)
        {
            Reach reach = this.reach(i, window);

            reaches.add(reach);
            span = Math.max(span, Math.max(reach.own.span(), reach.pose.span()));
        }

        Reach last = reaches.get(reaches.size() - 1);
        Map<String, MotionTrack> apart = this.apart(last, window);

        for (MotionTrack track : apart.values())
        {
            span = Math.max(span, track.span());
        }

        List<MotionSample> samples = new ArrayList<>();
        int steps = MotionTrack.steps(span);

        for (int step = 0; step <= steps; step++)
        {
            double fraction = steps == 0 ? 0D : (double) step / steps;
            MotionSample sample = this.sample((float) (span * fraction), fraction, actor, reaches, apart);

            /* The past ends there */
            if (sample == null)
            {
                break;
            }

            samples.add(sample);
        }

        return samples.isEmpty() ? STILL.samples(window) : samples;
    }

    private MotionTrack track(DoubleUnaryOperator hold, double window)
    {
        return MotionTrack.of(hold, this.now, window, this.first);
    }

    /** Of a form that holds the next one only the bone that holds it matters, which can have a time of its own. */
    private Reach reach(int index, double window)
    {
        Link link = this.links.get(index);
        String bone = index + 1 < this.links.size() ? this.links.get(index + 1).bone() : "";

        return new Reach(link, this.track(link.holds().transforms(), window), this.track(link.holds().pose(bone.isEmpty() ? null : bone), window));
    }

    /** The bones of the form that a Step of the Limb scope holds at another time than the rest. */
    private Map<String, MotionTrack> apart(Reach reach, double window)
    {
        MotionHolds holds = reach.link.holds();
        FormPlace present = holds.timeline().isEmpty() ? null : reach.link.places().at(this.now, true);

        if (present == null)
        {
            return Map.of();
        }

        DoubleUnaryOperator whole = holds.pose(null);
        Map<String, MotionTrack> apart = new HashMap<>();

        for (String bone : present.bones().keySet())
        {
            DoubleUnaryOperator hold = holds.pose(bone);

            if (hold == null ? whole != null : whole == null || hold.applyAsDouble(this.now) != whole.applyAsDouble(this.now))
            {
                apart.put(bone, this.track(hold, window));
            }
        }

        return apart;
    }

    private MotionSample sample(float age, double fraction, MotionTrack track, List<Reach> reaches, Map<String, MotionTrack> apart)
    {
        ActorPlace actor = track.at(fraction, this.actor, ActorPlace::blend);
        Matrix4f carrier = new Matrix4f();
        Matrix4f root = null;
        Matrix4f own = null;
        Map<String, Matrix4f> bones = Map.of();

        if (actor == null)
        {
            return null;
        }

        for (int i = 0; i < reaches.size(); i++)
        {
            Reach reach = reaches.get(i);
            FormPlace placed = reach.own.at(fraction, reach.link.places(), FormPlace::blend);
            FormPlace posed = reach.pose == reach.own ? placed : reach.pose.at(fraction, reach.link.places(), FormPlace::blend);

            if (placed == null || posed == null)
            {
                return null;
            }

            boolean last = i == reaches.size() - 1;

            if (i == 0)
            {
                root = new Matrix4f(actor.matrix()).mul(placed.own());
                own = new Matrix4f();
            }
            else
            {
                own = placed.own();
            }

            if (last)
            {
                bones = apart.isEmpty() ? posed.bones() : this.bones(fraction, reach, posed, apart);
            }
            else
            {
                carrier.mul(own).mul(posed.hold(reaches.get(i + 1).link.bone()));
            }
        }

        return bones == null ? null : new MotionSample(age, actor.position(), root, carrier, own, bones);
    }

    /** The bones, with the ones that are held apart as they were at their own time. */
    private Map<String, Matrix4f> bones(double fraction, Reach reach, FormPlace posed, Map<String, MotionTrack> apart)
    {
        Map<String, Matrix4f> bones = new HashMap<>(posed.bones());

        for (Map.Entry<String, MotionTrack> entry : apart.entrySet())
        {
            FormPlace place = entry.getValue().at(fraction, reach.link.places(), FormPlace::blend);

            if (place == null)
            {
                return null;
            }

            if (place.bones().containsKey(entry.getKey()))
            {
                bones.put(entry.getKey(), place.bones().get(entry.getKey()));
            }
        }

        return bones;
    }
}
