package mchorse.bbs_mod.modifiers.array;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.ModifierGate;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyVariables;
import mchorse.bbs_mod.modifiers.trail.GeneratorModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleEvaluator;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.DoubleFunction;

/**
 * Generator that draws the form again as copies set apart in space, like the Array modifier of Blender: each
 * copy is the previous one moved by a step made of a relative offset (a factor on the size of the form), a
 * constant offset and the transform of an offset object. The modifiers before it shape the state that is copied;
 * the ones after it run once per instance (original included). The planning lives in {@link ArrayPlanner}
 * and {@link ArrayStep}; rendering is an adapter.
 */
public class ArrayModifier extends GeneratorModifier
{
    /** The parameters that place the copies: with keys on them the past of a copy changes with the present. */
    private static final List<String> PLACE_PARAMS = List.of(
        "relative_x", "relative_y", "relative_z", "constant_x", "constant_y", "constant_z", "offset_space", "object_replay", "object_mode", "object_member"
    );

    private static final float LIMIT = 1000000F;

    /** {@link ArrayFitType} index. A float so a key can hold it (the keyed values are read as floats). */
    public final ValueFloat fitType = new ValueFloat("fit_type", 0F, 0F, 1F);
    /** Copies of a fixed count, the original included. A float for its keys; it is rounded when it is read. */
    public final ValueFloat count = new ValueFloat("count", 5F, 1F, (float) Integer.MAX_VALUE);
    /** Length in blocks a fit to length fills. */
    public final ValueFloat length = new ValueFloat("length", 5F, 0F, LIMIT);
    public final ValueFloat relativeX = new ValueFloat("relative_x", 1F, -LIMIT, LIMIT);
    public final ValueFloat relativeY = new ValueFloat("relative_y", 0F, -LIMIT, LIMIT);
    public final ValueFloat relativeZ = new ValueFloat("relative_z", 0F, -LIMIT, LIMIT);
    public final ValueFloat constantX = new ValueFloat("constant_x", 0F, -LIMIT, LIMIT);
    public final ValueFloat constantY = new ValueFloat("constant_y", 0F, -LIMIT, LIMIT);
    public final ValueFloat constantZ = new ValueFloat("constant_z", 0F, -LIMIT, LIMIT);
    /** {@link ArraySpace} index of the translation of the step. */
    public final ValueFloat offsetSpace = new ValueFloat("offset_space", 0F, 0F, 1F);
    /** Uid of the replay of the film whose position and turn, relative to this one, are part of the step (empty: none). */
    public final ValueString objectReplay = new ValueString("object_replay", "");
    /** {@link ArrayObjectMode} index: the whole replay, or one limb of its form. */
    public final ValueFloat objectMode = new ValueFloat("object_mode", 0F, 0F, 1F);
    /** Members mode: the path of the limb or body part in the form of the replay (empty: the whole replay). */
    public final ValueString objectMember = new ValueString("object_member", "");
    /** Ticks each copy lags behind the previous one. */
    public final ValueFloat delay = new ValueFloat("delay", 0F, 0F, 10000F);
    /** The delay also moves the place of the copy, not only its pose. */
    public final ValueBoolean delayPosition = new ValueBoolean("delay_position", false);
    /** Opacity of the last copy. */
    public final ValueFloat minOpacity = new ValueFloat("min_opacity", 1F, 0F, 1F);
    public final Interpolation fadeCurve = new Interpolation("fade_curve", Interpolations.MAP);
    /** The last copies are the most opaque. */
    public final ValueBoolean reverseOpacity = new ValueBoolean("reverse_opacity", false);
    public final ValueBoolean shadows = new ValueBoolean("shadows", false);
    public final ValueFloat fadeIn = new ValueFloat("fade_in", 0F, 0F, 10000F);
    /** Scope Form: also copy the body parts of the form. */
    /** Modifiers after the Array evaluate at the copy's own time instead of the current tick. */
    public final ValueBoolean laterUseCopyTime = new ValueBoolean("later_use_copy_time", false);

    public ArrayModifier()
    {
        this.add(this.fitType);
        this.add(this.count);
        this.add(this.length);
        this.add(this.relativeX);
        this.add(this.relativeY);
        this.add(this.relativeZ);
        this.add(this.constantX);
        this.add(this.constantY);
        this.add(this.constantZ);
        this.add(this.offsetSpace);
        this.add(this.objectReplay);
        this.add(this.objectMode);
        this.add(this.objectMember);
        this.add(this.delay);
        this.add(this.delayPosition);
        this.add(this.minOpacity);
        this.add(this.fadeCurve);
        this.add(this.reverseOpacity);
        this.add(this.shadows);
        this.add(this.fadeIn);
        this.add(this.laterUseCopyTime);
    }

    /** The most copies the settings allow: the setting of the game, or its default before the settings exist. */
    public static int maxCopies()
    {
        return BBSSettings.arrayMaxCopies == null ? ArraySettings.DEFAULT_MAX_COPIES : Math.max(1, BBSSettings.arrayMaxCopies.get());
    }

    @Override
    public Link getType()
    {
        return ArrayModifierType.ID;
    }

    /**
     * Parameters at a tick: keyed values (with the Variables rules in force on the host) for the animatable
     * ones, the stored value for the rest.
     */
    public ArraySettings settings(ModifierKeyframeContext keyContext, ModifierKeyframeMaps maps, float tick)
    {
        String id = this.instanceId.get();
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        int count = ModifierParamResolver.resolveInt(keyContext, maps, overrides, id, "count", tick, Math.round(this.count.get()));

        return new ArraySettings(
            ArrayFitType.fromIndex(ModifierParamResolver.resolveEnum(
                keyContext, maps, overrides, id, "fit_type", tick, Math.round(this.fitType.get()), ArrayFitType.OPTIONS.size()
            )),
            Math.max(1, count),
            this.keyedFloat(keyContext, maps, "length", tick, this.length.get()),
            this.keyedFloat(keyContext, maps, "relative_x", tick, this.relativeX.get()),
            this.keyedFloat(keyContext, maps, "relative_y", tick, this.relativeY.get()),
            this.keyedFloat(keyContext, maps, "relative_z", tick, this.relativeZ.get()),
            this.keyedFloat(keyContext, maps, "constant_x", tick, this.constantX.get()),
            this.keyedFloat(keyContext, maps, "constant_y", tick, this.constantY.get()),
            this.keyedFloat(keyContext, maps, "constant_z", tick, this.constantZ.get()),
            ArraySpace.fromIndex(ModifierParamResolver.resolveEnum(
                keyContext, maps, overrides, id, "offset_space", tick, Math.round(this.offsetSpace.get()), ArraySpace.OPTIONS.size()
            )),
            this.keyedFloat(keyContext, maps, "delay", tick, this.delay.get()),
            this.keyedFlag(keyContext, maps, "delay_position", tick, this.delayPosition.get()),
            this.keyedFloat(keyContext, maps, "min_opacity", tick, this.minOpacity.get()),
            this.fadeCurve.getKey(),
            null,
            this.keyedFlag(keyContext, maps, "reverse_opacity", tick, this.reverseOpacity.get()),
            this.keyedFlag(keyContext, maps, "shadows", tick, this.shadows.get()),
            this.keyedFloat(keyContext, maps, "fade_in", tick, this.fadeIn.get()),
            1D,
            maxCopies()
        );
    }

    /**
     * Factor on the opacity of every copy: the enabled switch times the envelope. The eye button wins over the
     * keys of enabled; there is no fade when it changes.
     */
    public double master(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        if (!ModifierGate.open(this, context, maps, tick))
        {
            return 0D;
        }

        return this.envelopeAt(context, maps, tick);
    }

    /**
     * Host for the planner: the size of the form, the offset object and the rule overrides per copy.
     *
     * @param firstTick first time the form existed
     * @param size      size of the form in blocks, or {@code null} for 1 block
     * @param object    the offset object relative to the form at a time, or {@code null} for none
     * @param overrides evaluates the rules for a copy's context and a tick, or {@code null}
     */
    public ArrayHost host(
        double firstTick,
        double[] size,
        DoubleFunction<ArrayTransform> object,
        BiFunction<InstanceContext, Double, ModifierOverrides> overrides
    )
    {
        return new ArrayHost()
        {
            @Override
            public double firstTick()
            {
                return firstTick;
            }

            @Override
            public String generatorId()
            {
                return ArrayModifier.this.instanceId.get();
            }

            @Override
            public double[] formSize()
            {
                return size == null ? ArrayHost.super.formSize() : size;
            }

            @Override
            public ArrayTransform objectOffset(double time)
            {
                return object == null ? null : object.apply(time);
            }

            @Override
            public ModifierOverrides overrides(InstanceContext base, double tick)
            {
                return overrides == null ? null : overrides.apply(base, tick);
            }
        };
    }

    @Override
    public boolean laterUsesCopyTime(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.keyedFlag(context, maps, "later_use_copy_time", tick, this.laterUseCopyTime.get());
    }

    /**
     * The scope at a tick. With scope keys (the weights of the Form and of the Limbs) it is the one whose weight is on while the
     * other is off, like the scope the panel shows; with none, or a mix of both, it is the stored scope.
     */
    @Override
    public ModifierScope scope(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        ModifierScope stored = this.targetFilter.getScope();

        if (maps == null || context == ModifierKeyframeContext.FORM_DEFAULTS || (stored != ModifierScope.FORM && stored != ModifierScope.LIMB))
        {
            return stored;
        }

        String id = this.instanceId.get();
        float epsilon = ModifierScopeWeights.applyEpsilon();
        boolean form = ModifierScopeWeights.resolveForm(context, maps, id, tick, this.targetFilter) > epsilon;
        boolean limb = ModifierScopeWeights.resolveLimb(context, maps, id, tick, this.targetFilter) > epsilon;

        return form != limb ? (limb ? ModifierScope.LIMB : ModifierScope.FORM) : stored;
    }

    @Override
    public boolean drawsCopies(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        float own = ModifierTimeline.of(ordered, context, maps).timeOf(TimeTarget.ANY, tick, this);

        return this.master(context, maps, own) > 0D
            && (this.settings(context, maps, own).fitType() == ArrayFitType.FIT_LENGTH || this.settings(context, maps, own).count() > 1);
    }

    /** The size of the form and the offset object come from the adapter; without them the level uses 1 block and no object. */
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
        /* The keyed parameters of an Array read the time of the Steps above it, as the ones of a Trail do */
        float own = ModifierTimeline.of(ordered, context, maps).timeOf(TimeTarget.ANY, tick, this);
        ArraySettings settings = withMaster(this.settings(context, maps, own), this.master(context, maps, own));
        ArrayHost host = this.host(
            firstTick,
            environment == null ? null : environment.formSize(),
            environment == null || environment.objects() == null ? null : environment.objects().of(this, context, maps, own),
            (instance, at) -> ModifierRuleEvaluator.evaluate(ordered, instance, context, maps, at.floatValue())
        );
        /* The poses of the copies run behind the present by their lag: the history has to reach back that far */
        double window = (ArrayPlanner.count(settings, host, own) - 1) * settings.delay();

        /* Where the copy k is relative to the form at a time: the step (which an object offset moves) applied k times, in the world axes */
        double[] size = host.formSize();
        int count = ArrayPlanner.count(settings, host, own);
        boolean world = settings.space() != ArraySpace.LOCAL;
        Object steady = this.placeKey(ordered, maps, settings, size);
        CopyNesting.Motion motion = new CopyNesting.Motion()
        {
            @Override
            public double[] offset(int copy, double time)
            {
                if (copy <= 0 || copy >= count)
                {
                    return new double[3];
                }

                ArrayTransform place = ArrayStep.of(settings, size, host.objectOffset(time)).placements(copy + 1).get(copy);

                return new double[] {place.tx(), place.ty(), place.tz()};
            }

            @Override
            public boolean local()
            {
                return !world;
            }

            @Override
            public Object key(int copy)
            {
                return steady == null || copy >= count ? null : List.of(steady, copy);
            }
        };

        return new CopyNesting.Level(ArrayPlanner.of(settings, host), window, host.objectOffset(own) == null ? null : motion, null);
    }

    /**
     * What the places of the copies depend on besides the time, or {@code null} when they are not the same function of it from one frame to the next:
     * something that places them has keys or a rule, or the object is a limb, which is read as it is drawn now.
     */
    private Object placeKey(List<Modifier> ordered, ModifierKeyframeMaps maps, ArraySettings settings, double[] size)
    {
        String id = this.instanceId.get();

        for (String param : PLACE_PARAMS)
        {
            if (maps != null && maps.varies(ModifierKeyframePaths.path(id, param)))
            {
                return null;
            }
        }

        boolean members = ArrayObjectMode.fromIndex(Math.round(this.objectMode.get())) == ArrayObjectMode.MEMBERS || maps != null && maps.decides(ModifierKeyframePaths.path(id, "object_mode"));
        boolean limb = members && (!this.objectMember.get().isEmpty() || maps != null && maps.decides(ModifierKeyframePaths.path(id, "object_member")));

        if (limb || ModifierRuleEvaluator.targets(ordered, id))
        {
            return null;
        }

        return List.of(
            id, this.objectReplay.get(), settings.space(), size[0], size[1], size[2], settings.relativeX(), settings.relativeY(), settings.relativeZ(),
            settings.constantX(), settings.constantY(), settings.constantZ()
        );
    }

    @Override
    public int getInstanceCount()
    {
        return Math.round(this.fitType.get()) == 0 ? Math.max(1, Math.min(maxCopies(), Math.round(this.count.get()))) : 1;
    }

    /**
     * Fixed-count defaults from the stored parameters (no keys, no rules, no object), for walks that only need
     * contexts. {@link ArrayPlanner} is the authority.
     */
    @Override
    public void configureInstance(InstanceContext.Builder instance)
    {
        if (instance.index() == 0)
        {
            return;
        }

        double offset = instance.index() * this.delay.get();

        instance.timeOffset(offset)
            .set(CopyVariables.DELAY.id(), offset)
            .set(CopyVariables.SHADOW.id(), this.shadows.get() ? 1D : 0D);
    }

    private static ArraySettings withMaster(ArraySettings s, double master)
    {
        return new ArraySettings(
            s.fitType(), s.count(), s.length(), s.relativeX(), s.relativeY(), s.relativeZ(), s.constantX(), s.constantY(), s.constantZ(),
            s.space(), s.delay(), s.delayPosition(), s.minOpacity(), s.interpolation(), s.opacityCurve(), s.reverseOpacity(), s.shadows(),
            s.fadeIn(), master, s.maxCopies()
        );
    }
}
