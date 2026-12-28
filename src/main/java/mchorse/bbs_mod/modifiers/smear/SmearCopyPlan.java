package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyLocalOffset;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopySeparation;
import mchorse.bbs_mod.modifiers.trail.TrailAnchor;
import mchorse.bbs_mod.modifiers.trail.TrailAxis;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.modifiers.trail.TrailThreshold;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The copies a Smear Frames leaves by itself, with its values already read. They are the ones of a Trail in time ({@link TrailPlanner}), or go along the direction by hand when there is
 * one, and get to a size of their own along the way. Zero-UI.
 *
 * @param copies    how many there are
 * @param delay     ticks from one to the next
 * @param behind    how far back the smear of the form reaches, in parts of its whole way (the time window, or the direction by hand): the copies start there, or it would cover them
 * @param window    ticks of that way
 * @param opacity   the one of the last copy
 * @param scale     the size of the last copy, on each axis
 * @param strength  times the opacity of all of them, 0 to 1
 * @param hideStill whether one is only seen once its limbs have moved away from it
 * @param apart     the most one gets apart from the next, in blocks; 0 is no limit
 * @param frame     which motion counts: with less than all of it they go with the actor
 */
record SmearCopyPlan(int copies, float delay, float behind, float window, float opacity, Vector3d scale, float strength, boolean hideStill, boolean shadows, float apart, MotionFrame frame)
{
    /** A shorter direction (blocks) says nothing. */
    private static final float NOTHING = 1.0E-4F;

    /** How much the fastest moment between two times counts, 0 to 1. */
    @FunctionalInterface
    interface Pace
    {
        double between(double from, double to);
    }

    /** The way of the limbs of the ones that hide, on the clock of the copies. */
    private record Host(String generatorId, double firstTick, TrailAxis travelAxis, CopySeparation separation, double gap, Pace pace) implements TrailHost
    {
        @Override
        public boolean freezeAt(double time)
        {
            return false;
        }

        /** They leave the form as it gets faster, and are at their place once it is as fast as the tolerance asks for. */
        @Override
        public double away(double tick, double lag)
        {
            return this.pace == null || !(lag > 0D) ? 1D : this.pace.between(tick - lag, tick);
        }

        /** What a rule changes are the values of the modifier, which are read. */
        @Override
        public boolean hasRules()
        {
            return false;
        }
    }

    private static TrailAnchor anchorOf(MotionFrame frame)
    {
        return switch (frame)
        {
            case WORLD -> TrailAnchor.WORLD;
            case FOLLOW_POSITION -> TrailAnchor.FOLLOW_POSITION;
            case FOLLOW_ROTATION, OWN -> TrailAnchor.FOLLOW_ROTATION;
        };
    }

    /** A direction by hand turns with the form, as the smear does. */
    private static Vector3f turned(Vector3f way, Form form)
    {
        return form == null ? way : form.transform.get().createRotation().transform(way, new Vector3f());
    }

    private TrailSettings settings()
    {
        /* Copies that are less than a tick apart are closer to the form. They are there or not: nothing but what is asked for changes their opacity */
        double close = Math.min(1D, this.delay);

        return new TrailSettings(this.copies, this.delay, this.opacity, "linear", false, 0D, anchorOf(this.frame).ordinal(), this.shadows, 0D)
            .withThreshold(new TrailThreshold(this.hideStill ? TrailThreshold.IMPLICIT_MIN * close : 0D, 0D, this.hideStill))
            .withMaster(this.strength);
    }

    /**
     * @param limbs  the chosen limbs that hang from no other of them; {@code null} for the whole form
     * @param travel how far the limbs went, or {@code null} when it is not known: then none hides nor comes closer
     * @param pace   how fast they went, or {@code null} when it does not matter or is not known
     */
    CopyNesting.Level inTime(String generator, double firstTick, Set<String> limbs, TrailAxis travel, Pace pace)
    {
        TrailSettings settings = this.settings();
        Host host = new Host(generator, firstTick, travel, CopySeparation.of(travel, this.apart), this.behind * this.window, pace);

        return new CopyNesting.Level((tick, parent) -> this.resized(TrailPlanner.plan(settings, host, tick, parent), limbs), settings.window() + host.gap());
    }

    /**
     * @param way   what is left behind, in blocks: the last copy is that far from the end of the smear of the form
     * @param world whether it is of the world, or turns with the form
     * @param form  what is copied, or {@code null} when it is not known
     */
    CopyNesting.Level byHand(String generator, Vector3f way, boolean world, Form form, Set<String> limbs)
    {
        Vector3f behind = world ? way : turned(way, form);

        return new CopyNesting.Level((tick, parent) -> this.resized(this.along(generator, behind, world, tick, parent), limbs), 0D);
    }

    /** All of them show the form as it is now. */
    private List<CopyInstance> along(String generator, Vector3f way, boolean world, double tick, InstanceContext parent)
    {
        TrailSettings settings = this.settings();
        List<CopyInstance> instances = new ArrayList<>();
        boolean seen = way.length() > NOTHING;

        for (int k = 0; k <= this.copies; k++)
        {
            double share = this.share(k);
            double at = k == 0 ? 0D : this.behind + share;
            double alpha = k == 0 ? 1D : TrailPlanner.opacity(settings, share) * this.strength;
            CopyLocalOffset local = world ? CopyLocalOffset.NONE : new CopyLocalOffset(way.x * at, way.y * at, way.z * at);

            instances.add(new CopyInstance(
                k, false, tick, k == 0 || seen, alpha, k == 0 || this.shadows, 0, world ? way.x * at : 0D, world ? way.y * at : 0D, world ? way.z * at : 0D, 1D, 1D, 1D,
                InstanceContext.builder(parent, k, this.copies + 1).generator(generator).alpha(alpha).build()
            ).withLocalOffset(local));
        }

        return instances;
    }

    /** @return how far along the copies one is: 0 for the form and 1 for the last of them */
    private double share(int copy)
    {
        return copy / (double) Math.max(1, this.copies);
    }

    private List<CopyInstance> resized(List<CopyInstance> instances, Set<String> limbs)
    {
        boolean along = this.frame != MotionFrame.WORLD;

        boolean same = this.scale.equals(1D, 1D, 1D);

        if (same && !along)
        {
            return instances;
        }

        List<CopyInstance> resized = new ArrayList<>(instances.size());

        for (int k = 0; k < instances.size(); k++)
        {
            CopyInstance instance = instances.get(k);

            if (k > 0 && instance.visible())
            {
                instance = along ? instance.goingAlong() : instance;
                instance = same ? instance : this.resized(instance, new Vector3d(1D).lerp(this.scale, this.share(k)), limbs);
            }

            resized.add(instance);
        }

        return resized;
    }

    /** A limb changes around its joint: the size of the whole copy is around the origin of the form, and the limb would come off it. */
    private CopyInstance resized(CopyInstance instance, Vector3d size, Set<String> limbs)
    {
        return limbs == null || limbs.contains(LimbTarget.SELF_SEGMENT)
            ? instance.withScale(size)
            : instance.withLimbs(CopyLimbDeltas.compose(instance.limbs(), CopyLimbDeltas.scaled(limbs, size)));
    }
}
