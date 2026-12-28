package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides, for one tick, which instances a Trail draws and what each one shows:
 * the time it represents, its opacity, whether it exists yet, and its per-copy
 * values (shadow, anchor, offsets, scale), after the keys and the Variables
 * rules. Instance 0 is the original (index 0 of {@code count = copies + 1}).
 *
 * <p><b>Follow mode</b> (default): copy {@code k} shows the form at
 * {@code tick - k * delay}; opacity follows the curve over {@code k / copies}.</p>
 *
 * <p><b>Freeze mode</b> (the host's keyed switch, read at the instant the copy
 * would represent when following): copy {@code k} is the snapshot taken at
 * {@code (floor(tick / X) - (k - 1)) * X}, kept where it was taken; its opacity
 * follows the curve over its age ({@code age / (copies * X)}), so it fades
 * continuously and the oldest vanishes. Because the switch is read per copy at
 * its own instant, copies that existed before a change keep their mode and new
 * ones use the new one. No extra state is kept: everything is a function of the
 * tick and the keys.</p>
 *
 * <p>A copy whose time is before {@code host.firstTick()} is hidden; once it
 * has a past it fades in over {@code fadeIn} ticks. Zero-UI.</p>
 */
public final class TrailPlanner
{
    private TrailPlanner()
    {
    }

    /** Opacity of a copy at {@code u} (0 newest, 1 oldest) along the curve, between 1 and the minimum. */
    public static double opacity(TrailSettings settings, double u)
    {
        return CopyOpacity.opacity(settings.opacityCurve(), settings.interpolation(), settings.minOpacity(), settings.reverseOpacity(), u);
    }

    /** The planner of a Trail with its settings and host bound. */
    public static CopyPlanner of(TrailSettings settings, TrailHost host)
    {
        return (tick, parent) -> plan(settings, host, tick, parent);
    }

    public static List<CopyInstance> plan(TrailSettings settings, TrailHost host, double tick)
    {
        return plan(settings, host, tick, InstanceContext.ROOT);
    }

    /**
     * @param parent context of an outer generator ({@link InstanceContext#ROOT} when none)
     */
    public static List<CopyInstance> plan(TrailSettings settings, TrailHost host, double tick, InstanceContext parent)
    {
        int copies = Math.max(0, settings.copies());
        int count = copies + 1;
        List<CopyInstance> instances = new ArrayList<>(count);

        instances.add(original(host == null ? "" : host.generatorId(), parent, count, tick));

        for (int k = 1; k <= copies; k++)
        {
            instances.add(copy(settings, host, tick, parent, k, copies, count));
        }

        return instances;
    }

    /**
     * Ticks since the copy appeared. A Freeze stamp appeared when it was left behind, so its life is its age; a copy that follows the
     * form appeared when its own clock reached the start of the form, so its life is the time it shows minus that start.
     *
     * @param delay the ticks the copy lags behind its parent instance
     */
    private static double life(boolean frozen, double tick, InstanceContext parent, double delay, double first)
    {
        return frozen ? delay : Math.max(0D, tick - parent.getTimeOffset() - delay - first);
    }

    /**
     * Ticks a stamp of Follow all runs the form behind the present. It grows with the age of the stamp, in the proportion the delay has to
     * the interval, instead of being the delay times the index: the index of a stamp goes up by one each time a new one is left behind, and
     * a lag that followed it would jump by a delay then and the pose of the stamp with it. The newest stamp is born at the present and the
     * oldest one reaches the lag of its place in the Trail just as it drops out.
     *
     * @param now    the present on the axis
     * @param target the place of the stamp on the axis
     */
    private static double liveLag(TrailSettings settings, TrailAxis axis, double notBefore, double tick, double now, double target)
    {
        double stamp = settings.stampSpacing();
        double ratio = stamp > 0D ? settings.followSpacing() / stamp : 1D;
        double at = now - (now - target) * ratio;
        double time = axis.timeAt(at, notBefore, tick);

        if (Double.isNaN(time))
        {
            time = axis.fallbackTime(at, tick);
        }

        return Math.max(0D, tick - time);
    }

    /** @return how far behind a copy is, in ticks, once it comes closer because what it follows goes too fast, or not fast enough */
    private static double lagOf(TrailHost host, CopySeparation separation, double tick, double lag, int copy)
    {
        double gap = host.gap();
        double within = separation == null ? lag : gap + separation.within(tick - gap, lag - gap, copy);

        return within * host.away(tick, within);
    }

    private static CopyInstance original(String generator, InstanceContext parent, int count, double tick)
    {
        return new CopyInstance(
            0, false, tick, true, 1D, true, 0, 0D, 0D, 0D, 1D, 1D, 1D,
            InstanceContext.builder(parent, 0, count).generator(generator).build()
        );
    }

    private static CopyInstance copy(
        TrailSettings settings,
        TrailHost host,
        double tick,
        InstanceContext parent,
        int k,
        int copies,
        int count
    )
    {
        TrailAxis axis = host.axis();
        double first = host.firstTick();
        double now = axis.value(tick);
        double notBefore = settings.distanceSpacing() ? Math.max(first, tick - Math.max(0D, settings.lookback())) : first;
        double follow = host.gap() + k * settings.followSpacing();
        double followTime = axis.timeAt(now - follow, notBefore, tick);
        double switchTime = Double.isNaN(followTime) ? axis.fallbackTime(now - follow, tick) : followTime;
        boolean frozen = settings.stampSpacing() > 0D && host.freezeAt(switchTime);
        double target;
        double u;

        if (frozen)
        {
            double spacing = settings.stampSpacing();

            target = (Math.floor(now / spacing) - (k - 1)) * spacing;
            u = clamp((now - target) / (copies * spacing));
        }
        else
        {
            target = now - follow;
            u = (double) k / copies;
        }

        double found = axis.timeAt(target, notBefore, tick);
        boolean exists = !Double.isNaN(found);
        double offset = tick - (exists ? found : axis.fallbackTime(target, tick));
        /* A stamp stays where it was left; only what follows the form comes closer to it */
        CopySeparation separation = frozen || settings.distanceSpacing() ? null : host.separation();

        /*
         * No rule targets this Trail, so the values of a copy are its settings. When the copy is not drawn (no past, or an opacity at or
         * under the one the renderers skip) it is returned as a light hidden copy and the rest of its values is not worked out: most copies
         * of a Trail nested in other generators.
         */
        if (!host.hasRules())
        {
            double lag = frozen ? offset : lagOf(host, separation, tick, offset, k);
            double plainTime = tick - lag;
            double plain = 0D;

            if ((exists || lag < offset) && plainTime >= first)
            {
                TrailThreshold limit = settings.threshold();
                TrailThreshold plainThreshold = new TrailThreshold(Math.max(0D, limit.minDistance()), Math.max(0D, limit.fade()), limit.hideWhenStill(), limit.separation());
                double ramp = settings.distanceSpacing() || settings.fadeIn() <= 0D
                    ? 1D
                    : TrailTransition.shape(settings.entryCurve(), (plainTime - first) / settings.fadeIn());
                double fadeOut = frozen
                    ? TrailTransition.factor(now - target, copies * settings.stampSpacing(), settings.transition(), settings.entryCurve(), settings.exitCurve())
                    : 1D;
                double travel = plainThreshold.separation() && plainThreshold.isOn()
                    ? 1D
                    : plainThreshold.factor(pathOf(plainThreshold, host), first, tick, plainTime, frozen ? 0D : 1D, settings.entryCurve(), settings.exitCurve());

                plain = clamp(opacity(settings, u)) * ramp * fadeOut * settings.master() * travel * lifeFactor(settings, lag);
            }

            if (plain <= 0.001D)
            {
                return new CopyInstance(
                    k, frozen, plainTime, false, 0D, false, 0, 0D, 0D, 0D, 1D, 1D, 1D,
                    InstanceContext.builder(parent, k, count).generator(host.generatorId()).timeOffset(lag).life(life(frozen, tick, parent, lag, first)).alpha(0D).build()
                );
            }
        }

        double alpha = opacity(settings, u);
        InstanceContext base = InstanceContext.builder(parent, k, count).generator(host.generatorId())
            .timeOffset(offset)
            .life(life(frozen, tick, parent, offset, first))
            .alpha(alpha)
            .set(TrailVariables.OPACITY.id(), alpha)
            .set(TrailVariables.DELAY.id(), offset)
            .set(TrailVariables.SHADOW.id(), settings.shadows() ? 1D : 0D)
            .set(TrailVariables.ANCHOR.id(), settings.anchor())
            .set(TrailVariables.FREEZE_MODE.id(), settings.freezeMode())
            .set(TrailVariables.MIN_DISTANCE.id(), settings.threshold().minDistance())
            .set(TrailVariables.FADE_DISTANCE.id(), settings.threshold().fade())
            .set(TrailVariables.HIDE_WHEN_STILL.id(), settings.threshold().hideWhenStill() ? 1D : 0D)
            .build();
        ModifierOverrides overrides = host.hasRules() ? host.overrides(base, tick) : null;
        String generator = host.generatorId();
        double opacity = clamp(value(base, overrides, generator, TrailVariables.OPACITY));
        double asked = value(base, overrides, generator, TrailVariables.DELAY);
        double finalDelay = frozen ? asked : lagOf(host, separation, tick, asked, k);
        double time = tick - finalDelay;
        boolean visible = (exists || finalDelay < asked) && time >= first;
        double ramp = settings.distanceSpacing() || settings.fadeIn() <= 0D
            ? (visible ? 1D : 0D)
            : TrailTransition.shape(settings.entryCurve(), (time - first) / settings.fadeIn());
        double transition = frozen
            ? TrailTransition.factor(now - target, copies * settings.stampSpacing(), settings.transition(), settings.entryCurve(), settings.exitCurve())
            : 1D;
        TrailThreshold threshold = new TrailThreshold(
            Math.max(0D, value(base, overrides, generator, TrailVariables.MIN_DISTANCE)),
            Math.max(0D, value(base, overrides, generator, TrailVariables.FADE_DISTANCE)),
            value(base, overrides, generator, TrailVariables.HIDE_WHEN_STILL) != 0D,
            settings.threshold().separation()
        );
        /* A Trail that counts the separation leaves this factor to the nesting, which knows the offsets the other generators give the copy */
        CopyFade fade = threshold.separation() && threshold.isOn()
            ? new CopyFade(threshold, pathOf(threshold, host), first, tick, time, frozen ? 0D : 1D, settings.entryCurve(), settings.exitCurve())
            : null;
        double travel = fade != null ? 1D : threshold.factor(pathOf(threshold, host), first, tick, time, frozen ? 0D : 1D, settings.entryCurve(), settings.exitCurve());
        double lived = lifeFactor(settings, finalDelay);
        double finalAlpha = visible ? opacity * ramp * transition * settings.master() * travel * lived : 0D;
        boolean shadow = value(base, overrides, generator, TrailVariables.SHADOW) != 0D;
        int anchor = (int) value(base, overrides, generator, TrailVariables.ANCHOR);
        int freezeMode = (int) value(base, overrides, generator, TrailVariables.FREEZE_MODE);
        double ox = value(base, overrides, generator, TrailVariables.TRANSLATE_X);
        double oy = value(base, overrides, generator, TrailVariables.TRANSLATE_Y);
        double oz = value(base, overrides, generator, TrailVariables.TRANSLATE_Z);
        double sx = value(base, overrides, generator, TrailVariables.SCALE_X);
        double sy = value(base, overrides, generator, TrailVariables.SCALE_Y);
        double sz = value(base, overrides, generator, TrailVariables.SCALE_Z);
        CopyRotation rotation = new CopyRotation(
            value(base, overrides, generator, TrailVariables.ROTATE_X),
            value(base, overrides, generator, TrailVariables.ROTATE_Y),
            value(base, overrides, generator, TrailVariables.ROTATE_Z),
            value(base, overrides, generator, TrailVariables.PIVOT_X),
            value(base, overrides, generator, TrailVariables.PIVOT_Y),
            value(base, overrides, generator, TrailVariables.PIVOT_Z)
        );
        Map<String, Double> limbValues = new LinkedHashMap<>();
        CopyLimbDeltas limbs = CopyLimbDeltas.read(overrides, generator, limbValues);
        InstanceContext.Builder builder = InstanceContext.builder(parent, k, count).generator(host.generatorId())
            .timeOffset(finalDelay)
            .life(life(frozen, tick, parent, finalDelay, first))
            .alpha(finalAlpha)
            .set(TrailVariables.OPACITY.id(), opacity)
            .set(TrailVariables.DELAY.id(), finalDelay)
            .set(TrailVariables.SHADOW.id(), shadow ? 1D : 0D)
            .set(TrailVariables.ANCHOR.id(), anchor)
            .set(TrailVariables.FREEZE_MODE.id(), freezeMode)
            .set(TrailVariables.MIN_DISTANCE.id(), threshold.minDistance())
            .set(TrailVariables.FADE_DISTANCE.id(), threshold.fade())
            .set(TrailVariables.HIDE_WHEN_STILL.id(), threshold.hideWhenStill() ? 1D : 0D)
            .set(TrailVariables.TRANSLATE_X.id(), ox)
            .set(TrailVariables.TRANSLATE_Y.id(), oy)
            .set(TrailVariables.TRANSLATE_Z.id(), oz)
            .set(TrailVariables.SCALE_X.id(), sx)
            .set(TrailVariables.SCALE_Y.id(), sy)
            .set(TrailVariables.SCALE_Z.id(), sz)
            .set(TrailVariables.ROTATE_X.id(), rotation.x())
            .set(TrailVariables.ROTATE_Y.id(), rotation.y())
            .set(TrailVariables.ROTATE_Z.id(), rotation.z())
            .set(TrailVariables.PIVOT_X.id(), rotation.pivotX())
            .set(TrailVariables.PIVOT_Y.id(), rotation.pivotY())
            .set(TrailVariables.PIVOT_Z.id(), rotation.pivotZ());

        for (Map.Entry<String, Double> entry : limbValues.entrySet())
        {
            builder.set(entry.getKey(), entry.getValue());
        }

        InstanceContext context = builder.build();

        return new CopyInstance(
            k, frozen, time, visible, finalAlpha, shadow, anchor, ox, oy, oz, sx, sy, sz, context, List.of(), rotation, limbs,
            frozen && (TrailFreezeMode.fromIndex(freezeMode) == TrailFreezeMode.POSITION || TrailAnchor.fromIndex(anchor).isLive()),
            frozen && TrailAnchor.fromIndex(anchor).isLive() ? liveLag(settings, axis, notBefore, tick, now, target) : 0D,
            CopyLocalOffset.NONE,
            fade
        );
    }

    /**
     * Factor of a copy that is {@code age} ticks old: 1 while it is younger than the longest life less the fade, then it fades out
     * over the fade ticks (a cut when there are none) and is gone. 1 always when the life is not limited.
     */
    private static double lifeFactor(TrailSettings settings, double age)
    {
        double max = settings.maxLife();

        if (max <= 0D)
        {
            return 1D;
        }

        double fade = Math.min(max, settings.lifeFade());

        return fade > 0D ? clamp((max - age) / fade) : (age < max ? 1D : 0D);
    }

    private static TrailAxis pathOf(TrailThreshold threshold, TrailHost host)
    {
        return threshold.hideWhenStill() ? host.travelAxis() : host.pathAxis();
    }

    private static double value(InstanceContext base, ModifierOverrides overrides, String generator, ExposedVariable variable)
    {
        return ModifierParamResolver.resolveInstanceValue(base, overrides, generator, variable);
    }

    private static double clamp(double value)
    {
        return Math.max(0D, Math.min(1D, value));
    }
}
