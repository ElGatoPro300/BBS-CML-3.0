package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionMoves;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Leaves in each copy only the limbs and the body parts that moved since the moment it shows, for the generators that ask for it ({@link CopyGenerator#moves}). What stood still would be drawn right
 * where the form is. A limb is there whole or not at all: how fast it went tells how far the copy is ({@link #fastest}), and not its opacity.
 * A copy of a copy is told from the one it is of. Zero-UI.
 */
public final class CopyMoves implements CopyPace
{
    /**
     * A form of the tree that is copied.
     *
     * @param hold the form it hangs from when it goes along with it, or {@code null} when it is looked at by itself
     * @param bone the bone of that form it hangs from
     * @param tops see {@link MotionMoves}
     */
    private record Place(Form hold, String bone, Set<String> tops)
    {}

    /** The motion one generator looks at. */
    private final class Watch
    {
        private final CopyGenerator generator;
        private final MotionSettings settings;
        private final boolean bodyParts;
        /** Whether its copies are of the whole form, which changes its size around its origin. */
        private final boolean whole;
        private final Vector3d lastSize;
        private final Map<Form, Place> places = new IdentityHashMap<>();
        /** By form, and by the time the copies are told from. */
        private final Map<Form, Map<Double, MotionMoves>> moves = new IdentityHashMap<>();

        private Watch(CopyGenerator generator, MotionSettings settings, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
        {
            this.generator = generator;
            this.settings = settings;
            this.bodyParts = generator.copiesBodyParts(context, maps, tick);
            this.whole = generator.scope(context, maps, tick) != ModifierScope.LIMB;
            this.lastSize = this.whole ? generator.lastSize(source.ordered(), context, maps, tick) : new Vector3d(1D);
            this.collect(source.form(), "", null, "", this.whole ? null : CopyReach.outermost(source.form(), generator.limbs(context, maps, tick).keySet(), bones));
        }

        private void collect(Form form, String prefix, Form hold, String bone, Set<String> chosen)
        {
            Set<String> tops = new HashSet<>();

            if (chosen != null)
            {
                if (chosen.contains(prefix + LimbTarget.SELF_SEGMENT))
                {
                    tops.add(PieceReach.FORM);
                }

                for (String each : bones.of(form).keySet())
                {
                    if (chosen.contains(prefix + LimbTarget.boneId(each)))
                    {
                        tops.add(each);
                    }
                }
            }
            else if (hold == null)
            {
                tops.add(PieceReach.FORM);
            }

            this.places.put(form, tops.isEmpty() ? new Place(hold, bone, Set.of(PieceReach.FORM)) : new Place(null, "", tops));

            for (BodyPart part : form.parts.getAllTyped())
            {
                if (part.getForm() != null)
                {
                    this.collect(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), form, part.bone.get(), chosen);
                }
            }
        }

        /** @return how much what a bone did between two times counts, 0 to 1 */
        private float between(Form form, String bone, double from, double to)
        {
            Place place = this.places.get(form);
            MotionMoves moves = this.movesAt(form, place, to);
            String known = moves.knows(bone) ? bone : bones.of(form).getOrDefault(bone, PieceReach.FORM);
            float own = moves.since(known, to - from);

            return own >= 1F || place.hold() == null ? own : Math.max(own, this.between(place.hold(), place.bone(), from, to));
        }

        /** @return the same for the fastest of what is copied */
        private float fastest(double from, double to)
        {
            float fastest = 0F;

            for (Map.Entry<Form, Place> entry : this.places.entrySet())
            {
                CopyReach.Shown shown = reach == null ? null : reach.of(entry.getKey());

                if (reach == null ? entry.getValue().hold() == null || this.bodyParts : shown != null && !shown.isHidden())
                {
                    fastest = Math.max(fastest, this.movesAt(entry.getKey(), entry.getValue(), to).fastest(to - from));
                }
            }

            return fastest;
        }

        private MotionMoves movesAt(Form form, Place place, double to)
        {
            return this.moves.computeIfAbsent(form, (key) -> new HashMap<>()).computeIfAbsent(to, (time) -> this.movesOf(form, place, time));
        }

        private MotionMoves movesOf(Form form, Place place, double time)
        {
            /* What carries it is counted where it hangs from, and here only what it does by itself */
            MotionSettings settings = place.hold() == null ? this.settings
                : new MotionSettings(this.settings.window(), MotionFrame.OWN, this.settings.cutDistance(), this.settings.tolerance(), null, false);

            return new MotionMoves((age) -> motion.source(form, time - age), motion.shape(form), this.bodyParts, settings, motion.facesCamera(form), place.tops(), window);
        }
    }

    /**
     * What a copy ends up as.
     *
     * @param reach what it shows, or {@code null} for everything
     */
    public record Seen(CopyInstance instance, CopyReach reach)
    {}

    private final CopySource source;
    private final Form root;
    private final CopyReach reach;
    private final CopyReach.Bones bones;
    private final CopyMotion motion;
    private final double window;
    private final List<Watch> watches = new ArrayList<>();

    /**
     * @param root   the form of the actor
     * @param reach  what the generators show of it, or {@code null} for everything
     * @param window how far back the copies reach, in ticks
     * @return {@code null} when no generator of the source asks for it
     */
    public static CopyMoves of(
        CopySource source, Form root, CopyReach reach, CopyReach.Bones bones, CopyMotion motion, double window, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick
    )
    {
        CopyMoves moves = new CopyMoves(source, root, reach, bones, motion, window);

        for (CopyGenerator generator : source.generators())
        {
            MotionSettings settings = generator.moves(source.ordered(), context, maps, tick);

            if (settings != null)
            {
                moves.watches.add(moves.new Watch(generator, settings, context, maps, tick));
            }
        }

        return moves.watches.isEmpty() ? null : moves;
    }

    private CopyMoves(CopySource source, Form root, CopyReach reach, CopyReach.Bones bones, CopyMotion motion, double window)
    {
        this.source = source;
        this.root = root;
        this.reach = reach;
        this.bones = bones;
        this.motion = motion;
        this.window = window;
    }

    @Override
    public float fastest(CopyGenerator generator, double from, double to)
    {
        for (Watch watch : this.watches)
        {
            if (watch.generator == generator)
            {
                return watch.fastest(from, to);
            }
        }

        return 1F;
    }

    /**
     * @param lead the time the copies start from
     * @return the copy with only what moved
     */
    public Seen see(CopyInstance instance, double lead)
    {
        Map<Watch, double[]> times = new HashMap<>();
        Vector3d size = new Vector3d(1D);

        for (Watch watch : this.watches)
        {
            InstanceContext copy = instance.context().of(watch.generator.modifier().instanceId.get());

            if (copy != null && copy.getIndex() > 0)
            {
                times.put(watch, new double[] {copy.copyTime(lead), copy.getParent().copyTime(lead)});
                size.mul(new Vector3d(1D).lerp(watch.lastSize, copy.getT()));
            }
        }

        if (times.isEmpty())
        {
            return new Seen(instance, this.reach);
        }

        CopyReach moved = CopyReach.moved(this.root, this.source.form(), this.reach, this.bones, (form, bone) ->
        {
            for (Map.Entry<Watch, double[]> entry : times.entrySet())
            {
                if (!(entry.getKey().between(form, bone, entry.getValue()[0], entry.getValue()[1]) > 0F))
                {
                    return 0F;
                }
            }

            return 1F;
        });

        return new Seen(moved == this.reach || moved.isEmpty() || size.equals(1D, 1D, 1D) || !(size.x > 0D && size.y > 0D && size.z > 0D) ? instance : this.resized(instance, moved, size), moved);
    }

    /** The size of a copy is around the origin of the form, and a limb that is alone would come off its joint: it changes around that. */
    private CopyInstance resized(CopyInstance instance, CopyReach moved, Vector3d size)
    {
        Set<String> limbs = new HashSet<>();

        this.collectShown(this.source.form(), "", moved, limbs);

        /* All of the form is there, and only something that hangs from it is not */
        if (limbs.contains(LimbTarget.SELF_SEGMENT))
        {
            return instance;
        }

        return instance.withScale(new Vector3d(1D).div(size)).withLimbs(CopyLimbDeltas.compose(instance.limbs(), CopyLimbDeltas.scaled(CopyReach.outermost(this.source.form(), limbs, this.bones), size)));
    }

    private void collectShown(Form form, String prefix, CopyReach moved, Set<String> out)
    {
        CopyReach.Shown shown = moved.of(form);

        if (shown == null)
        {
            return;
        }

        if (shown.whole() > CopyReach.HIDDEN)
        {
            out.add(prefix + LimbTarget.SELF_SEGMENT);
        }

        shown.limbs().forEach((bone) -> out.add(prefix + LimbTarget.boneId(bone)));

        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.collectShown(part.getForm(), LimbTarget.childPrefix(prefix, part.getUid()), moved, out);
            }
        }
    }
}
