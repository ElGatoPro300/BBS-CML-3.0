package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.IInstanceGenerator;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.step.StepTimeline;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.DoubleFunction;

/**
 * Generator that draws the form again as delayed, fading copies (or, in freeze
 * mode, as fading snapshots). The modifiers before it shape the state that is
 * copied; the ones after it run once per instance (original included). The
 * planning, history and time model live in {@link TrailPlanner},
 * {@link TrailHistory} and {@link TrailSampler}; rendering is an adapter.
 */
public class TrailModifier extends Modifier implements IInstanceGenerator, CopyGenerator
{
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
        this.add(this.distance);
        this.add(this.breakDistance);
        this.add(this.lookback);
        this.add(this.timeDensity);
        this.add(this.transition);
        this.add(this.enabledTransition);
        this.add(this.minDistance);
        this.add(this.distanceFade);
        this.add(this.hideWhenStill);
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
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "delay", tick, this.delay.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "min_opacity", tick, this.minOpacity.get()),
            this.fadeCurve.getKey(),
            ModifierParamResolver.resolveBooleanHost(keyContext, maps, id, "reverse_opacity", tick, this.reverseOpacity.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "freeze_interval", tick, this.freezeInterval.get()),
            this.anchor.get(),
            this.shadows.get(),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "fade_in", tick, this.fadeIn.get()),
            this.spacing.get() == 1,
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "distance", tick, this.distance.get()),
            this.lookback.get()
        ).withTransition(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "transition", tick, this.transition.get()),
            TrailTransitionCurve.of(this.transitionIn, this.transitionInKeyed.get() ? this.transitionInChannel : null),
            TrailTransitionCurve.of(this.transitionOut, this.transitionOutKeyed.get() ? this.transitionOutChannel : null)
        ).withOpacityCurve(
            TrailTransitionCurve.of(this.fadeCurve, this.fadeCurveKeyed.get() ? this.fadeCurveChannel : null)
        ).withThreshold(new TrailThreshold(
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "min_distance", tick, this.minDistance.get()),
            ModifierParamResolver.resolveFloatHost(keyContext, maps, id, "distance_fade", tick, this.distanceFade.get()),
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
        return this.host(firstTick, keyContext, maps, overrides, axis, pathAxis, overrides != null);
    }

    /** @param hasRules whether the Variables modifiers of the host have rules (see {@link CopyHost#hasRules()}) */
    public TrailHost host(
        double firstTick,
        ModifierKeyframeContext keyContext,
        ModifierKeyframeMaps maps,
        BiFunction<InstanceContext, Double, ModifierOverrides> overrides,
        TrailAxis axis,
        TrailAxis pathAxis,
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
    public Modifier modifier()
    {
        return this;
    }

    /** Data saved before the option was common to every type: its own key {@code propagate} is the common {@code include_body_parts}. */
    @Override
    public void fromData(BaseType data)
    {
        super.fromData(data);

        if (data != null && data.isMap() && data.asMap().has("propagate"))
        {
            this.targetFilter.includeBodyParts.set(data.asMap().getBool("propagate"));
        }
    }

    @Override
    public boolean copiesBodyParts(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.targetFilter.includeBodyParts.get();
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
        float own = StepTimeline.leadTime(ordered, this, context, maps, tick);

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
        float own = StepTimeline.leadTime(ordered, this, context, maps, tick);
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

        /* Spaced by distance, the Trail can follow each copy of an Array after it along the path of the copy (the form and its place around it),
         * not only the path of the form: a copy that turns around an object goes on moving when the form stands still */
        if (used.distanceSpacing() && environment != null && environment.formPosition() != null)
        {
            DoubleFunction<double[]> position = environment.formPosition();
            double breakDistance = this.breakDistance.get();
            double start = Math.max(firstTick, tick - Math.max(1D, used.lookback()));

            retarget = (offset, local) ->
            {
                TrailAxis following = TrailCopyPath.axis(position, offset, local, start, breakDistance);

                return TrailPlanner.of(used, this.host(firstTick, context, maps, rules, following, following, hasRules));
            };
        }

        return new CopyNesting.Level(
            settings,
            this.host(firstTick, context, maps, rules, axis == null ? TrailAxis.IDENTITY : axis, path, hasRules),
            retarget
        );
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
