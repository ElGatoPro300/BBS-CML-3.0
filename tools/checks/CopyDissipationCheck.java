import mchorse.bbs_mod.modifiers.array.ArrayFitType;
import mchorse.bbs_mod.modifiers.array.ArrayHost;
import mchorse.bbs_mod.modifiers.array.ArrayModifier;
import mchorse.bbs_mod.modifiers.array.ArrayPlanner;
import mchorse.bbs_mod.modifiers.array.ArraySettings;
import mchorse.bbs_mod.modifiers.array.ArraySpace;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overlay.OverlayTextureTracks;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureMode;
import mchorse.bbs_mod.modifiers.overlay.TransitionTextureModifier;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyTiming;
import mchorse.bbs_mod.modifiers.trail.TrailHost;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.trail.TrailPlanner;
import mchorse.bbs_mod.modifiers.trail.TrailSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Checks the step of a dissipation that each copy of an Array and of a Trail is given, for the texture of a form and of a body
 * part: the time of the copy above the generator, the present below it unless it asks for the time of the copy. Plain Java: it
 * reads what the modifier lays, and makes no pixels.
 */
public final class CopyDissipationCheck
{
    private static final double NOW = 15D;
    private static final List<String> TRACKS = List.of("self", "bp/part/self");
    private static final Link FIRST = Link.bbs("textures/first.png");
    private static final Link SECOND = Link.bbs("textures/second.png");

    private static int failures;

    private static final TransitionTextureModifier transition = new TransitionTextureModifier();
    private static final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");
    private static final List<String> paths = new ArrayList<>();

    @SuppressWarnings("unchecked")
    public static void main(String[] args)
    {
        String id = transition.instanceId.get();

        transition.mode.set((float) TransitionTextureMode.DISSIPATION.ordinal());
        transition.replace.set(true);

        for (String track : TRACKS)
        {
            String path = OverlayTextureTracks.pathOf(id, maps.getActiveBank(id), track);
            KeyframeChannel<Link> channel = (KeyframeChannel<Link>) maps.getOrCreate(path, KeyframeFactories.LINK);

            channel.insert(0F, FIRST);
            channel.insert(20F, SECOND);
            paths.add(path);
        }

        /* An Array whose copies are 5 and 10 ticks behind: only their pose, or their place too */
        for (boolean delayPosition : new boolean[] {false, true})
        {
            ArrayModifier array = new ArrayModifier();
            ArraySettings settings = new ArraySettings(
                ArrayFitType.FIXED_COUNT, 3, 0D, 0D, 0D, 0D, 1D, 0D, 0D, ArraySpace.LOCAL, 5D, delayPosition,
                1D, "linear", null, false, false, 0D, 1D, ArraySettings.DEFAULT_MAX_COPIES
            );
            List<CopyInstance> copies = ArrayPlanner.plan(settings, arrayHost(), NOW);
            String name = "Array" + (delayPosition ? " that delays the position" : "");

            check(steps(array, copies, true), List.of(120, 60), name + ", the transition above it: each copy at its time");
            check(steps(array, copies, false), List.of(180, 180), name + ", below it: all at the present");
            array.laterUseCopyTime.set(true);
            check(steps(array, copies, false), List.of(120, 60), name + ", below it asking for the time of the copy");
        }

        TrailModifier trail = new TrailModifier();
        List<CopyInstance> copies = TrailPlanner.plan(new TrailSettings(2, 5D, 0.1D, "linear", false, 0D, 0, false, 0D), trailHost(), NOW);

        check(steps(trail, copies, true), List.of(120, 60), "Trail, the transition above it: each copy at its time");
        check(steps(trail, copies, false), List.of(180, 180), "Trail, below it: all at the present");
        trail.laterUseCopyTime.set(true);
        check(steps(trail, copies, false), List.of(120, 60), "Trail, below it asking for the time of the copy");

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("CopyDissipationCheck ok");
    }

    /** The step of the two copies, the same for both textures, read as the film reads them. */
    private static List<Integer> steps(Modifier generator, List<CopyInstance> copies, boolean above)
    {
        List<Modifier> ordered = above ? List.of(transition, generator) : List.of(generator, transition);
        List<Integer> steps = new ArrayList<>();

        for (int i = 1; i < copies.size(); i++)
        {
            CopyInstance copy = copies.get(i);
            Map<Modifier, Float> ticks = CopyTiming.modifierTicks(ordered, List.of((CopyGenerator) generator), copy, NOW);
            float tick = ticks.getOrDefault(transition, (float) copy.poseTime(NOW));
            Integer step = null;

            for (String path : paths)
            {
                TextureLayer layer = transition.reader(ModifierKeyframeContext.FILM_REPLAY, maps, tick, null, paths).read(path, null, 255, true);
                int own = layer == null || layer.transition() == null ? -1 : layer.transition().step();

                step = step == null || step == own ? own : -2;
            }

            steps.add(step);
        }

        return steps;
    }

    private static ArrayHost arrayHost()
    {
        return new ArrayHost()
        {
            @Override
            public double firstTick()
            {
                return 0D;
            }

            @Override
            public String generatorId()
            {
                return "array";
            }
        };
    }

    private static TrailHost trailHost()
    {
        return new TrailHost()
        {
            @Override
            public double firstTick()
            {
                return 0D;
            }

            @Override
            public boolean freezeAt(double time)
            {
                return false;
            }

            @Override
            public String generatorId()
            {
                return "trail";
            }
        };
    }

    private static void check(List<Integer> found, List<Integer> wanted, String name)
    {
        if (!found.equals(wanted))
        {
            failures++;
            System.out.println("FAIL " + name + ": " + found + " instead of " + wanted);
        }
    }
}
