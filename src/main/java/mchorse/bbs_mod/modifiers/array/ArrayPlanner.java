package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.trail.CopyInstance;
import mchorse.bbs_mod.modifiers.trail.CopyLimbDeltas;
import mchorse.bbs_mod.modifiers.trail.CopyLocalOffset;
import mchorse.bbs_mod.modifiers.trail.CopyOpacity;
import mchorse.bbs_mod.modifiers.trail.CopyPlanner;
import mchorse.bbs_mod.modifiers.trail.CopyRotation;
import mchorse.bbs_mod.modifiers.trail.CopyVariables;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides, for one tick, which instances an Array draws and what each one shows: where it is (the step applied
 * {@code k} times), its opacity, whether it exists yet, and its per-copy values (shadow, offsets, scale), after
 * the keys and the Variables rules. Instance 0 is the original.
 *
 * <p>The place of copy {@code k} is the step of {@link ArrayStep} applied {@code k} times, measured in the local
 * frame of the form ({@link CopyLocalOffset}) or in the world axes. By default the copy is the form as it is now
 * and only its pose and animation run {@code k * delay} ticks behind (a live pose, as the Follow all anchor does).
 * With the delay of the position on, the copy is the form as it was {@code k * delay} ticks ago, set apart by the
 * step read at that instant.</p>
 *
 * <p>A copy whose pose would come from before the form existed is hidden; once it has a past it fades in over
 * {@code fadeIn} ticks. Zero-UI.</p>
 */
public final class ArrayPlanner
{
    private ArrayPlanner()
    {
    }

    /** The planner of an Array with its settings and host bound. */
    public static CopyPlanner of(ArraySettings settings, ArrayHost host)
    {
        return (tick, parent) -> plan(settings, host, tick, parent);
    }

    /**
     * The number of instances the settings produce at a tick, the original included: the given count, or as
     * many steps as fit in the length; never more than the maximum.
     */
    public static int count(ArraySettings settings, ArrayHost host, double tick)
    {
        int max = Math.max(1, settings.maxCopies());

        if (settings.fitType() == ArrayFitType.FIT_LENGTH)
        {
            return ArrayStep.of(settings, host.formSize(), host.objectOffset(tick)).fit(settings.length(), max);
        }

        return Math.max(1, Math.min(max, settings.count()));
    }

    public static List<CopyInstance> plan(ArraySettings settings, ArrayHost host, double tick)
    {
        return plan(settings, host, tick, InstanceContext.ROOT);
    }

    /**
     * @param parent context of an outer generator ({@link InstanceContext#ROOT} when none)
     */
    public static List<CopyInstance> plan(ArraySettings settings, ArrayHost host, double tick, InstanceContext parent)
    {
        int count = count(settings, host, tick);
        double[] size = host.formSize();
        List<ArrayTransform> places = ArrayStep.of(settings, size, host.objectOffset(tick)).placements(count);
        List<CopyInstance> instances = new ArrayList<>(count);

        instances.add(new CopyInstance(
            0, false, tick, true, 1D, true, 0, 0D, 0D, 0D, 1D, 1D, 1D,
            InstanceContext.builder(parent, 0, count).generator(host.generatorId()).build()
        ));

        for (int k = 1; k < count; k++)
        {
            instances.add(copy(settings, host, tick, parent, k, count, places.get(k), size));
        }

        return instances;
    }

    private static CopyInstance copy(
        ArraySettings settings,
        ArrayHost host,
        double tick,
        InstanceContext parent,
        int k,
        int count,
        ArrayTransform place,
        double[] size
    )
    {
        double first = host.firstTick();
        double lag = k * settings.delay();
        double u = count > 1 ? (double) k / (count - 1) : 0D;
        double alpha = CopyOpacity.opacity(settings.opacityCurve(), settings.interpolation(), settings.minOpacity(), settings.reverseOpacity(), u);
        boolean local = settings.space() == ArraySpace.LOCAL;
        /* The place a delayed position reads the step at: the object may have moved since */
        ArrayTransform moved = settings.delayPosition() && lag > 0D
            ? ArrayStep.of(settings, size, host.objectOffset(tick - lag)).placements(k + 1).get(k)
            : place;
        InstanceContext base = InstanceContext.builder(parent, k, count).generator(host.generatorId())
            .timeOffset(lag)
            .life(Math.max(0D, tick - parent.getTimeOffset() - lag - first))
            .alpha(alpha)
            .set(CopyVariables.OPACITY.id(), alpha)
            .set(CopyVariables.DELAY.id(), lag)
            .set(CopyVariables.SHADOW.id(), settings.shadows() ? 1D : 0D)
            .set(CopyVariables.TRANSLATE_X.id(), local ? 0D : moved.tx())
            .set(CopyVariables.TRANSLATE_Y.id(), local ? 0D : moved.ty())
            .set(CopyVariables.TRANSLATE_Z.id(), local ? 0D : moved.tz())
            .set(CopyVariables.ROTATE_X.id(), moved.rx())
            .set(CopyVariables.ROTATE_Y.id(), moved.ry())
            .set(CopyVariables.ROTATE_Z.id(), moved.rz())
            .set(CopyVariables.SCALE_X.id(), moved.sx())
            .set(CopyVariables.SCALE_Y.id(), moved.sy())
            .set(CopyVariables.SCALE_Z.id(), moved.sz())
            .build();
        ModifierOverrides overrides = host.overrides(base, tick);
        String generator = host.generatorId();
        double opacity = CopyOpacity.clamp(value(base, overrides, generator, CopyVariables.OPACITY));
        double finalLag = Math.max(0D, value(base, overrides, generator, CopyVariables.DELAY));
        double pose = tick - finalLag;
        boolean visible = pose >= first;
        double ramp = settings.fadeIn() <= 0D ? (visible ? 1D : 0D) : CopyOpacity.clamp((pose - first) / settings.fadeIn());
        double finalAlpha = visible ? opacity * ramp * settings.master() : 0D;
        boolean shadow = value(base, overrides, generator, CopyVariables.SHADOW) != 0D;
        double ox = value(base, overrides, generator, CopyVariables.TRANSLATE_X);
        double oy = value(base, overrides, generator, CopyVariables.TRANSLATE_Y);
        double oz = value(base, overrides, generator, CopyVariables.TRANSLATE_Z);
        double sx = value(base, overrides, generator, CopyVariables.SCALE_X);
        double sy = value(base, overrides, generator, CopyVariables.SCALE_Y);
        double sz = value(base, overrides, generator, CopyVariables.SCALE_Z);
        CopyRotation rotation = new CopyRotation(
            value(base, overrides, generator, CopyVariables.ROTATE_X),
            value(base, overrides, generator, CopyVariables.ROTATE_Y),
            value(base, overrides, generator, CopyVariables.ROTATE_Z),
            value(base, overrides, generator, CopyVariables.PIVOT_X),
            value(base, overrides, generator, CopyVariables.PIVOT_Y),
            value(base, overrides, generator, CopyVariables.PIVOT_Z)
        );
        Map<String, Double> limbValues = new LinkedHashMap<>();
        CopyLimbDeltas limbs = CopyLimbDeltas.read(overrides, generator, limbValues);
        InstanceContext.Builder builder = InstanceContext.builder(parent, k, count).generator(host.generatorId())
            .timeOffset(finalLag)
            .life(Math.max(0D, tick - parent.getTimeOffset() - finalLag - first))
            .alpha(finalAlpha)
            .set(CopyVariables.OPACITY.id(), opacity)
            .set(CopyVariables.DELAY.id(), finalLag)
            .set(CopyVariables.SHADOW.id(), shadow ? 1D : 0D)
            .set(CopyVariables.TRANSLATE_X.id(), ox)
            .set(CopyVariables.TRANSLATE_Y.id(), oy)
            .set(CopyVariables.TRANSLATE_Z.id(), oz)
            .set(CopyVariables.SCALE_X.id(), sx)
            .set(CopyVariables.SCALE_Y.id(), sy)
            .set(CopyVariables.SCALE_Z.id(), sz)
            .set(CopyVariables.ROTATE_X.id(), rotation.x())
            .set(CopyVariables.ROTATE_Y.id(), rotation.y())
            .set(CopyVariables.ROTATE_Z.id(), rotation.z())
            .set(CopyVariables.PIVOT_X.id(), rotation.pivotX())
            .set(CopyVariables.PIVOT_Y.id(), rotation.pivotY())
            .set(CopyVariables.PIVOT_Z.id(), rotation.pivotZ());

        for (Map.Entry<String, Double> entry : limbValues.entrySet())
        {
            builder.set(entry.getKey(), entry.getValue());
        }

        InstanceContext context = builder.build();
        CopyLocalOffset offset = local ? new CopyLocalOffset(moved.tx(), moved.ty(), moved.tz()) : CopyLocalOffset.NONE;
        boolean delayed = settings.delayPosition();

        /* The place is read at the delayed instant with the delay of the position; otherwise the pose alone runs behind the present */
        return new CopyInstance(
            k, false, delayed ? pose : tick, visible, finalAlpha, shadow, 0, ox, oy, oz, sx, sy, sz, context, List.of(), rotation, limbs,
            !delayed && finalLag > 0D, delayed ? 0D : finalLag, offset
        );
    }

    private static double value(InstanceContext base, ModifierOverrides overrides, String generator, ExposedVariable variable)
    {
        return ModifierParamResolver.resolveInstanceValue(base, overrides, generator, variable);
    }
}
