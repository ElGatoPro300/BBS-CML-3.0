package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.DoublePredicate;

/**
 * Generator that draws the form again as delayed, fading copies (or, in freeze
 * mode, as fading snapshots). The modifiers before it shape the state that is
 * copied; the ones after it run once per instance (original included). The
 * planning, history and time model live in {@link TrailPlanner},
 * {@link TrailHistory} and {@link TrailSampler}; rendering is an adapter.
 */
public class TrailModifier extends GeneratorModifier
{
    /** The shortest stretch, in ticks, the path of a copy is kept for. */
    private static final double MIN_STRETCH = 20D;

    /** Copies besides the original. Not keyed (an integer channel). */
    public final ValueInt copies = new ValueInt("copies", 4, 0, 1000);
    /** Ticks each copy lags behind the previous one. */
    public final ValueFloat delay = new ValueFloat("delay", 2F, 0F, 10000F);
    /** Opacity of the last copy. */
    public final ValueFloat minOpacity = new ValueFloat("min_opacity", 0.1F, 0F, 1F);
    /** The opacity along the copies: an interpolation with arguments, or the keyframed curve when its flag is on. */
    public final Interpolation fadeCurve = new Interpolation("fade_curve", Interpolations.MAP);
    public final ValueBoolean fadeCurveKeyed = new ValueBoolean("fade_curve_keyed", false);
    public final KeyframeChannel<Double> fadeCurveChannel = new KeyframeChannel<>("fade_curve_channel", KeyframeFactories.DOUBLE);
    /** The oldest copies are the most opaque. */
    public final ValueBoolean reverseOpacity = new ValueBoolean("reverse_opacity", false);
    /** Freeze mode: copies are snapshots (animatable, held between keys). */
    public final ValueBoolean freeze = new ValueBoolean("freeze", false);
    public final ValueFloat freezeInterval = new ValueFloat("freeze_interval", 10F, 0F, 10000F);
    /** Default {@link TrailAnchor} index of frozen copies. */
    public final ValueInt anchor = new ValueInt("anchor", 0, 0, 3);
    /** What a frozen copy keeps of its instant ({@link TrailFreezeMode}): not keyed, a rule can set it per copy. */
    public final ValueInt freezeMode = new ValueInt("freeze_mode", 0, 0, 1);
    public final ValueBoolean shadows = new ValueBoolean("shadows", false);
    public final ValueFloat fadeIn = new ValueFloat("fade_in", 4F, 0F, 10000F);
    /** Scope Form: also copy the body parts of the form. */
    /** Modifiers after the Trail evaluate at the copy's own time instead of the current tick. */
    public final ValueBoolean laterUseCopyTime = new ValueBoolean("later_use_copy_time", false);

    /** Spacing of the copies: 0 = time, 1 = path distance. Stored. */
    public final ValueInt spacing = new ValueInt("spacing", 0, 0, 1);
    /** Time spacing: blocks one copy gets apart from the next at most, by how far the form or its limbs go ({@link #limbTravel}); 0 is no limit. Animatable. */
    public final ValueFloat maxSeparation = new ValueFloat("max_separation", 0F, 0F, 100000F);
    /** Distance spacing: path length between copies (animatable, held per copy). */
    public final ValueFloat distance = new ValueFloat("distance", 1F, 0F, 100000F);
    /** Distance spacing: a step longer than this is a cut, not travel. */
    public final ValueFloat breakDistance = new ValueFloat("break_distance", 8F, 0F, 100000F);
    /** Distance spacing: ticks a copy may reach back to. */
    public final ValueFloat lookback = new ValueFloat("lookback", 200F, 0F, 100000F);
    /** Rate the past is read at (1 = normal); the integral of it is the time axis. Animatable. */
    public final ValueFloat timeDensity = new ValueFloat("time_density", 1F, 0F, 100F);

    /** Axis units fixed copies take to enter and leave (0 = off). Animatable. */
    public final ValueFloat transition = new ValueFloat("transition", 0F, 0F, 100000F);

    /** Entry and exit curves of the transition: an interpolation, or the keyframed curve when its flag is on. */
    public final Interpolation transitionIn = new Interpolation("transition_in", Interpolations.MAP);
    public final Interpolation transitionOut = new Interpolation("transition_out", Interpolations.MAP);
    public final ValueBoolean transitionInKeyed = new ValueBoolean("transition_in_keyed", false);
    public final ValueBoolean transitionOutKeyed = new ValueBoolean("transition_out_keyed", false);
    public final KeyframeChannel<Double> transitionInChannel = new KeyframeChannel<>("transition_in_channel", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> transitionOutChannel = new KeyframeChannel<>("transition_out_channel", KeyframeFactories.DOUBLE);

    /** Ticks of the fade after a keyed {@code enabled} changes (0 = a plain switch). Animatable. */
    public final ValueFloat enabledTransition = new ValueFloat("enabled_transition", 0F, 0F, 100000F);

    /** Minimum path (blocks) the form must move before copies show; 0 = off. Animatable. */
    public final ValueFloat minDistance = new ValueFloat("min_distance", 0F, 0F, 100000F);
    /** Blocks over which a copy reaches full opacity after the minimum. Animatable. */
    public final ValueFloat distanceFade = new ValueFloat("distance_fade", (float) TrailThreshold.DEFAULT_FADE, 0F, 100000F);
    /** Copies vanish again when the form stops; off keeps them once they have shown. */
    public final ValueBoolean hideWhenStill = new ValueBoolean("hide_when_still", true);
    /** Whether it is the limbs that have to stop, or that go too fast, the chosen ones or all of them, and not the form. Stored. */
    public final ValueBoolean limbTravel = new ValueBoolean("limb_travel", false);
    /** A copy disappears when it is {@link #maxLife} ticks old (off: copies age out only through the spacing, and not at all in Distance spacing while the form stands still). */
    public final ValueBoolean limitLife = new ValueBoolean("limit_life", false);
    public final ValueFloat maxLife = new ValueFloat("max_life", 100F, 0F, 100000F);
    /** Ticks before the end of its life over which a copy fades out. */
    public final ValueFloat lifeFade = new ValueFloat("life_fade", 40F, 0F, 100000F);
    /** The distance of a copy also counts how far an Array sets it apart from the form. */
    public final ValueBoolean separation = new ValueBoolean("separation", false);

    public TrailModifier()
    {
        this.add(this.copies);
        this.add(this.delay);
        this.add(this.minOpacity);
        this.add(this.fadeCurve);
        this.add(this.fadeCurveKeyed);
        this.add(this.fadeCurveChannel);
        this.add(this.reverseOpacity);
        this.add(this.freeze);
        this.add(this.freezeInterval);
        this.add(this.anchor);
        this.add(this.freezeMode);
        this.add(this.shadows);
        this.add(this.fadeIn);
        this.add(this.laterUseCopyTime);
        this.add(this.spacing);
        this.add(this.maxSeparation);
        this.add(this.distance);
        this.add(this.breakDistance);
        this.add(this.lookback);
        this.add(this.timeDensity);
        this.add(this.transition);
        this.add(this.enabledTransition);
        this.add(this.minDistance);
        this.add(this.distanceFade);
        this.add(this.hideWhenStill);
        this.add(this.limbTravel);
        this.add(this.separation);
        this.add(this.limitLife);
        this.add(this.maxLife);
        this.add(this.lifeFade);
        this.add(this.transitionIn);
        this.add(this.transitionOut);
        this.add(this.transitionInKeyed);
        this.add(this.transitionOutKeyed);
        this.add(this.transitionInChannel);
        this.add(this.transitionOutChannel);

        this.fadeCurveChannel.insert(0, 0D);
        this.fadeCurveChannel.insert((float) TrailTransitionCurve.CHANNEL_WIDTH, 1D);
        this.transitionInChannel.insert(0, 0D);
        this.transitionInChannel.insert((float) TrailTransitionCurve.CHANNEL_WIDTH, 1D);
        this.transitionOutChannel.insert(0, 0D);
        this.transitionOutChannel.insert((float) TrailTransitionCurve.CHANNEL_WIDTH, 1D);
    }

    @Override
    public Link getType()
    {
        return TrailModifierType.ID;
    }

    /**
     * Parameters at a tick: keyed values (with the Variables rules in force on
     * the host) for the animatable ones, the stored value for the rest.
     */
    public TrailSettings settings(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        int copies = this.copies.get();

        if (overrides != null && overrides.has(id, "copies"))
        {
            copies = (int) Math.round(overrides.apply(id, "copies", ExposedVariable.ValueType.INT, copies));
        }

        return new TrailSettings(
            Math.max(0, copies),
            this.keyedFloat(keyContext, maps, "delay", tick, this.delay.get()),
            this.keyedFloat(keyContext, maps, "min_opacity", tick, this.minOpacity.get()),
            this.fadeCurve.getKey(),
            this.keyedFlag(keyContext, maps, "reverse_opacity", tick, this.reverseOpacity.get()),
            this.keyedFloat(keyContext, maps, "freeze_interval", tick, this.freezeInterval.get()),
            this.anchor.get(),
            this.shadows.get(),
            this.keyedFloat(keyContext, maps, "fade_in", tick, this.fadeIn.get()),
            this.spacing.get() == 1,
            this.keyedFloat(keyContext, maps, "distance", tick, this.distance.get()),
            this.lookback.get()
        ).withTransition(
            this.keyedFloat(keyContext, maps, "transition", tick, this.transition.get()),
            TrailTransitionCurve.of(this.transitionIn, this.transitionInKeyed.get() ? this.transitionInChannel : null),
            TrailTransitionCurve.of(this.transitionOut, this.transitionOutKeyed.get() ? this.transitionOutChannel : null)
        ).withOpacityCurve(
            TrailTransitionCurve.of(this.fadeCurve, this.fadeCurveKeyed.get() ? this.fadeCurveChannel : null)
        ).withThreshold(new TrailThreshold(
            this.keyedFloat(keyContext, maps, "min_distance", tick, this.minDistance.get()),
            this.keyedFloat(keyContext, maps, "distance_fade", tick, this.distanceFade.get()),
            this.hideWhenStill.get(),
            this.separation.get()
        )).withFreezeMode(this.freezeMode.get()).withMaxLife(this.limitLife.get() ? this.maxLife.get() : 0D, this.lifeFade.get());
    }

    /**
     * Host for the planner: the keyed freeze switch read at any instant, and the
     * rule overrides per copy.
     *
     * @param firstTick first time the form existed
     * @param overrides evaluates the rules for a copy's context and a tick, or {@code null}
     */
    public TrailHost host(
        double firstTick,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        BiFunction<InstanceContext, Double, ModifierOverrides> overrides
    )
    {
        return this.host(firstTick, keyContext, maps, overrides, TrailAxis.IDENTITY, null);
    }

    /**
     * @param axis     the axis the copies are spaced on (time, warped time or path length)
     * @param pathAxis the path length of the form for the minimum-travel threshold, or {@code null}
     */
    public TrailHost host(
        double firstTick,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        BiFunction<InstanceContext, Double, ModifierOverrides> overrides,
        TrailAxis axis,
        TrailAxis pathAxis
    )
    {
        return this.host(firstTick, keyContext, maps, overrides, axis, pathAxis, null, null, overrides != null);
    }

    /**
     * @param travel   how far the limbs went, or {@code null} to go by the form
     * @param separation the most the copies get apart from each other, or {@code null} for no limit
     * @param hasRules whether the Variables modifiers of the host have rules (see {@link CopyHost#hasRules()})
     */
    public TrailHost host(
        double firstTick,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        BiFunction<InstanceContext, Double, ModifierOverrides> overrides,
        TrailAxis axis,
        TrailAxis pathAxis,
        TrailAxis travel,
        CopySeparation separation,
        boolean hasRules
    )
    {
        return new TrailHost()
        {
            @Override
            public boolean hasRules()
            {
                return hasRules;
            }

            @Override
            public TrailAxis axis()
            {
                return axis;
            }

            @Override
            public TrailAxis pathAxis()
            {
                return pathAxis;
            }

            @Override
            public TrailAxis travelAxis()
            {
                return travel == null ? pathAxis : travel;
            }

            @Override
            public CopySeparation separation()
            {
                return separation;
            }

            @Override
            public double firstTick()
            {
                return firstTick;
            }

            @Override
            public boolean freezeAt(double time)
            {
                return ModifierParamResolver.resolveBoolean(
                    keyContext, maps, null, TrailModifier.this.instanceId.get(), "freeze", (float) time, TrailModifier.this.freeze.get()
                );
            }

            @Override
            public String generatorId()
            {
                return TrailModifier.this.instanceId.get();
            }

            @Override
            public ModifierOverrides overrides(InstanceContext base, double tick)
            {
                return overrides == null ? null : overrides.apply(base, tick);
            }
        };
    }

    @Override
    public boolean measuresLimbs(ModifierKeyframeMaps maps)
    {
        return this.limbTravel.get() && !this.isMuted() && (this.hideWhenStill.get() || this.measuresSeparation(maps));
    }

    /** Whether the copies can come closer to each other: with Distance spacing they are as far apart as it says. */
    public boolean measuresSeparation(ModifierKeyframeMaps maps)
    {
        return this.spacing.get() == 0 && this.mayAct(maps, "max_separation", this.maxSeparation);
    }

    @Override
    public double cutDistance()
    {
        return this.breakDistance.get();
    }

    @Override
    public boolean laterUsesCopyTime(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.laterUseCopyTime.get();
    }

    @Override
    public ModifierScope scope(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.targetFilter.getScope();
    }

    @Override
    public boolean drawsCopies(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        /* The keyed parameters of a Trail read the stepped time of the Steps above it (its fade holds between steps) */
        float own = ModifierTimeline.of(ordered, context, maps).timeOf(TimeTarget.ANY, tick, this);

        return TrailFactors.master(this, context, maps, own) > 0D && this.settings(context, maps, own).copies() > 0;
    }

    @Override
    public CopyNesting.Level level(
        List<Modifier> ordered,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        double firstTick,
        float tick,
        boolean allowDistance,
        CopyEnvironment environment
    )
    {
        TrailAxisProvider axes = environment == null ? null : environment.axes();
        float own = ModifierTimeline.of(ordered, context, maps).timeOf(TimeTarget.ANY, tick, this);
        TrailSettings settings = this.settings(context, maps, own);

        if (!allowDistance)
        {
            settings = settings.withTimeSpacing();
        }

        settings = settings.withMaster(TrailFactors.master(this, context, maps, own));

        TrailAxis axis = axes == null ? null : axes.of(this, settings.distanceSpacing());
        /* The path the minimum-travel threshold reads; lazy, so it costs nothing while the threshold is off. */
        TrailAxis path = axes == null || !allowDistance ? null : axes.of(this, true);

        BiFunction<InstanceContext, Double, ModifierOverrides> rules = (instance, at) -> ModifierRuleEvaluator.evaluate(ordered, instance, context, maps, at.floatValue());
        boolean hasRules = ModifierRuleEvaluator.targets(ordered, this.instanceId.get());
        TrailSettings used = settings;
        CopyNesting.Retarget retarget = null;

        /* Spaced by distance, the Trail can follow each copy the generators after it move along the path of that copy (the form and its places
         * around it), not only the path of the form: a copy that turns around an object goes on moving when the form stands still */
        if (used.distanceSpacing() && environment != null && environment.path() != null)
        {
            CopyEnvironment.FormPath form = environment.path();

            retarget = (places, earliest) ->
            {
                TrailAxis following = this.pathOf(form, places, firstTick, earliest, used.lookback(), maps);

                return TrailPlanner.of(used, this.host(firstTick, context, maps, rules, following, following, null, null, hasRules));
            };
        }

        TrailAxis travel = path == null ? null : axes.travel(this);
        CopySeparation separation = CopySeparation.of(travel == null ? path : travel, this.keyedFloat(context, maps, "max_separation", own, this.maxSeparation.get()));

        return new CopyNesting.Level(
            settings,
            this.host(firstTick, context, maps, rules, axis == null ? TrailAxis.IDENTITY : axis, path, travel, separation, hasRules),
            retarget
        );
    }

    /**
     * The path of a copy this Trail follows, kept by the host between frames when it can be. The copies that follow the form need it as far back as
     * the Trail looks: it starts at the last whole stretch before that, so it is made again only once in a while. The stamps of the freeze mode are
     * left at every so many blocks of the <b>whole</b> path: from a start that moves on with the film they would move with it, so for them it goes
     * from the first tick. When the past of the copy changes with the present (keys on what places the copies) nothing can be kept, and the path is
     * made for the window of the Trail in every frame.
     */
    private TrailAxis pathOf(CopyEnvironment.FormPath form, List<CopyNesting.Place> places, double firstTick, double earliest, double lookback, ModifierKeyframeMaps maps)
    {
        String id = this.instanceId.get();
        double breakDistance = this.breakDistance.get();
        double window = Math.max(firstTick, earliest - Math.max(1D, lookback));
        boolean stamps = this.freeze.get() || maps != null && maps.decides(ModifierKeyframePaths.path(id, "freeze"));
        double stretch = Math.max(MIN_STRETCH, Math.ceil(lookback));
        long index = stamps ? 0L : (long) Math.floor((window - firstTick) / stretch);
        double start = firstTick + index * stretch;
        DoublePredicate active = (time) -> form.active(this, time);
        /* Two stretches can be asked for in one frame (a Trail after another one), so each has its slot */
        StringBuilder slot = new StringBuilder(id).append('/').append(index % 2L);
        List<Object> key = new ArrayList<>();

        key.add(start);
        key.add(breakDistance);
        key.add(this.enabled.get());

        for (CopyNesting.Place place : places)
        {
            slot.append('#').append(place.level()).append(':').append(place.copy());
            key.add(place.key());
        }

        TrailAxis kept = key.contains(null) ? null : form.kept(slot.toString(), key, () -> TrailCopyPath.axis(form::position, places, active, start, breakDistance));

        return kept == null ? TrailCopyPath.axis(form::position, places, active, window, breakDistance) : kept;
    }

    @Override
    public int getInstanceCount()
    {
        return Math.max(0, this.copies.get()) + 1;
    }

    /**
     * Follow-mode defaults from the stored parameters (no keys, no rules), for
     * walks that only need contexts. {@link TrailPlanner} is the authority.
     */
    @Override
    public void configureInstance(InstanceContext.Builder instance)
    {
        if (instance.index() == 0)
        {
            return;
        }

        int copies = Math.max(1, this.copies.get());
        double offset = instance.index() * this.delay.get();
        double alpha = TrailPlanner.opacity(
            new TrailSettings(
                copies, this.delay.get(), this.minOpacity.get(), this.fadeCurve.getKey(),
                this.reverseOpacity.get(), this.freezeInterval.get(), this.anchor.get(), this.shadows.get(), this.fadeIn.get()
            ),
            (double) instance.index() / copies
        );

        instance.timeOffset(offset).alpha(alpha)
            .set(TrailVariables.OPACITY.id(), alpha)
            .set(TrailVariables.DELAY.id(), offset)
            .set(TrailVariables.SHADOW.id(), this.shadows.get() ? 1D : 0D)
            .set(TrailVariables.ANCHOR.id(), this.anchor.get())
            .set(TrailVariables.FREEZE_MODE.id(), this.freezeMode.get());
    }
}
