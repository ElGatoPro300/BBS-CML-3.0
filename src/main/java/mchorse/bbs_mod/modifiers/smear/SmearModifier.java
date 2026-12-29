package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.motion.MotionEntry;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.runtime.ModifierGate;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.modifiers.trail.CopyEnvironment;
import mchorse.bbs_mod.modifiers.trail.CopyGenerator;
import mchorse.bbs_mod.modifiers.trail.CopyNesting;
import mchorse.bbs_mod.modifiers.trail.CopyPace;
import mchorse.bbs_mod.modifiers.trail.CopyReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;

import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Smear Frames: what moves fast is stretched back along the way it came, as the smears drawn by hand do. It can also leave copies behind, each one with its own smear. */
public class SmearModifier extends MotionModifier implements IGeometryModifier, CopyGenerator
{
    public static final Link ID = Link.bbs("smear_frames");
    public static final float DEFAULT_WINDOW = 2F;
    public static final float MIN_NOISE_SCALE = 0.25F;
    public static final float MAX_BLOCK_SIZE = 64F;
    public static final float MAX_SEED = 1000000F;
    public static final float MAX_PATTERN = 100000F;
    public static final float MIN_PATTERN_SCALE = SmearPattern.MIN_SCALE;
    public static final float MAX_PATTERN_SCALE = SmearPattern.MAX_SCALE;
    /** The keyed values of the pattern of the dissolve; the last three are the ones of its stagger. */
    public static final List<String> PATTERN_PARAMS = List.of(
        "dissolve_position_x", "dissolve_position_y", "dissolve_position_z", "dissolve_rotation_x", "dissolve_rotation_y", "dissolve_rotation_z",
        "dissolve_scale_x", "dissolve_scale_y", "dissolve_scale_z", "dissolve_stagger_x", "dissolve_stagger_y", "dissolve_stagger_z"
    );
    public static final float MAX_ENTRY = 40F;

    /** After its instance id, in the table of the faces: what it does to all of a copy. */
    private static final String COPY = "/copy";
    /** How many moments are looked at to find when the modifier was switched on, and how many times the time between two of them is halved. */
    private static final int ENTRY_MOMENTS = 8;
    private static final int ENTRY_HALVES = 6;

    /** How it is stretched ({@link SmearMode}). Stored, not keyed. */
    public final ValueString mode = new ValueString("mode", SmearMode.SIMPLE.id);
    /** Times the way the piece made in the window. */
    public final ValueFloat amount = new ValueFloat("amount", 1F, 0F, 100F);
    /** Blocks; 0 is no limit. A limit is for small things too: the far side of something big goes that much in a small part of a turn. */
    public final ValueFloat maxLength = new ValueFloat("max_length", 0F, 0F, 1000F);
    /** 0 leaves it all behind, 1 puts it all in front. */
    public final ValueFloat lead = new ValueFloat("lead", 0F, 0F, 1F);
    /** How much it gets thinner to keep its volume. */
    public final ValueFloat squash = new ValueFloat("squash", 0F, 0F, 1F);
    /** Ticks it takes to be complete since a limb starts to move or the modifier is switched on; meanwhile and after it does not go behind where that motion started. 0 is at once. */
    public final ValueFloat entryTime = new ValueFloat("entry_time", 0F, 0F, MAX_ENTRY);
    /** Curved: how much shorter some parts of its end are, and how wide they are in texels. */
    public final ValueFloat noise = new ValueFloat("noise", 0F, 0F, 1F);
    public final ValueFloat noiseScaleX = new ValueFloat("noise_scale_x", 2F, MIN_NOISE_SCALE, 256F);
    public final ValueFloat noiseScaleY = new ValueFloat("noise_scale_y", 2F, MIN_NOISE_SCALE, 256F);
    public final ValueFloat noiseScaleZ = new ValueFloat("noise_scale_z", 2F, MIN_NOISE_SCALE, 256F);
    /** How much is gone at the end of it, how far from the leading side that starts, and the side of the blocks in texels. */
    public final ValueFloat dissolve = new ValueFloat("dissolve", 0F, 0F, 1F);
    public final ValueFloat dissolveStart = new ValueFloat("dissolve_start", 0F, 0F, 1F);
    public final ValueFloat blockSize = new ValueFloat("block_size", 1F, 1F, MAX_BLOCK_SIZE);
    public final ValueFloat seed = new ValueFloat("seed", 0F, 0F, MAX_SEED);
    /** How the pattern of the blocks that go is laid, here and in the copies ({@link SmearPattern}): moved in texels, turned in degrees and stretched, on the axes of each limb. */
    public final ValueFloat dissolvePositionX = pattern("position_x");
    public final ValueFloat dissolvePositionY = pattern("position_y");
    public final ValueFloat dissolvePositionZ = pattern("position_z");
    public final ValueFloat dissolveRotationX = pattern("rotation_x");
    public final ValueFloat dissolveRotationY = pattern("rotation_y");
    public final ValueFloat dissolveRotationZ = pattern("rotation_z");
    public final ValueFloat dissolveScaleX = new ValueFloat("dissolve_scale_x", 1F, MIN_PATTERN_SCALE, MAX_PATTERN_SCALE);
    public final ValueFloat dissolveScaleY = new ValueFloat("dissolve_scale_y", 1F, MIN_PATTERN_SCALE, MAX_PATTERN_SCALE);
    public final ValueFloat dissolveScaleZ = new ValueFloat("dissolve_scale_z", 1F, MIN_PATTERN_SCALE, MAX_PATTERN_SCALE);
    /** Whether its rows slide by how stretched it is, besides the next three. Stored, not keyed. */
    public final ValueBoolean dissolveAutoStagger = new ValueBoolean("dissolve_auto_stagger", true);
    /** How far its rows slide along each axis, each one its own way: 1 is as long as what is stretched, and a negative one goes the other way. */
    public final ValueFloat dissolveStaggerX = pattern("stagger_x");
    public final ValueFloat dissolveStaggerY = pattern("stagger_y");
    public final ValueFloat dissolveStaggerZ = pattern("stagger_z");
    /** Whether the body parts that are over the surface go as the surface they hang from does, in every scope and with its very same pattern. Stored, not keyed. */
    public final ValueBoolean stickBodyParts = new ValueBoolean("stick_body_parts", true);

    /** How many copies it leaves behind; with none the rest of them does nothing. Not keyed (an integer channel). */
    public final ValueInt copies = new ValueInt("copies", 0, 0, 1000);
    /** How far behind the end of the smear of the form the last copy is, in time windows; under 1 that end comes closer too, and at 0 all of them are on the form. The ones before are spread evenly from the form to it, so more of them are closer together and not further behind. */
    public final ValueFloat copyReach = new ValueFloat("copy_reach", 1F, 0F, 100F);
    /** The opacity and the size of the last copy; the ones before go from the form to it. */
    public final ValueFloat copyOpacity = new ValueFloat("copy_opacity", 0.1F, 0F, 1F);
    public final ValueFloat copyScaleX = new ValueFloat("copy_scale_x", 1F, 0F, 100F);
    public final ValueFloat copyScaleY = new ValueFloat("copy_scale_y", 1F, 0F, 100F);
    public final ValueFloat copyScaleZ = new ValueFloat("copy_scale_z", 1F, 0F, 100F);
    /** How much of the last copy is gone, all over it; the ones before go from nothing to it. In the blocks of {@link #dissolve}. */
    public final ValueFloat copyDissolve = new ValueFloat("copy_dissolve", 0F, 0F, 1F);
    /** Blocks one copy gets apart from the next at most, by how far their limbs go; 0 is no limit. */
    public final ValueFloat copyMaxSeparation = new ValueFloat("copy_max_separation", 0F, 0F, 100000F);
    /** The limbs that leave copies, or none for the ones that smear. Stored, not keyed. */
    public final ValueStringKeys copyLimbs = new ValueStringKeys("copy_limbs");
    /** Whether a copy is only seen once its limbs have moved away from it. Stored, not keyed. */
    public final ValueBoolean copyHideStill = new ValueBoolean("copy_hide_still", true);
    /** Whether the copies have a tolerance of their own for that, and not the one of the smear. Stored, not keyed; the next one too. */
    public final ValueBoolean copyOwnTolerance = new ValueBoolean("copy_own_tolerance", false);
    public final ValueString copyToleranceBy = new ValueString("copy_tolerance_by", MotionTolerance.By.SPEED.id);
    /** The same as the ones of the smear, for its copies. */
    public final ValueFloat copyMinSpeed = new ValueFloat("copy_min_speed", 0.3F, 0F, 100F);
    public final ValueFloat copySpeedFade = new ValueFloat("copy_speed_fade", 0.2F, 0F, 100F);
    public final ValueFloat copyMinTurn = new ValueFloat("copy_min_turn", 10F, 0F, 360F);
    public final ValueFloat copyTurnFade = new ValueFloat("copy_turn_fade", 10F, 0F, 360F);
    /** Whether they have the round shadow of the game (the one of a shader pack is always cast). Stored, not keyed. */
    public final ValueBoolean copyShadows = new ValueBoolean("copy_shadows", false);

    private static ValueFloat pattern(String id)
    {
        return new ValueFloat("dissolve_" + id, 0F, -MAX_PATTERN, MAX_PATTERN);
    }

    public SmearModifier()
    {
        super(DEFAULT_WINDOW);

        this.add(this.mode);
        this.add(this.amount);
        this.add(this.maxLength);
        this.add(this.lead);
        this.add(this.squash);
        this.add(this.entryTime);
        this.add(this.noise);
        this.add(this.noiseScaleX);
        this.add(this.noiseScaleY);
        this.add(this.noiseScaleZ);
        this.add(this.dissolve);
        this.add(this.dissolveStart);
        this.add(this.blockSize);
        this.add(this.seed);
        this.add(this.dissolvePositionX);
        this.add(this.dissolvePositionY);
        this.add(this.dissolvePositionZ);
        this.add(this.dissolveRotationX);
        this.add(this.dissolveRotationY);
        this.add(this.dissolveRotationZ);
        this.add(this.dissolveScaleX);
        this.add(this.dissolveScaleY);
        this.add(this.dissolveScaleZ);
        this.add(this.dissolveAutoStagger);
        this.add(this.dissolveStaggerX);
        this.add(this.dissolveStaggerY);
        this.add(this.dissolveStaggerZ);
        this.add(this.stickBodyParts);
        this.add(this.copies);
        this.add(this.copyReach);
        this.add(this.copyOpacity);
        this.add(this.copyScaleX);
        this.add(this.copyScaleY);
        this.add(this.copyScaleZ);
        this.add(this.copyDissolve);
        this.add(this.copyMaxSeparation);
        this.add(this.copyLimbs);
        this.add(this.copyHideStill);
        this.add(this.copyOwnTolerance);
        this.add(this.copyToleranceBy);
        this.add(this.copyMinSpeed);
        this.add(this.copySpeedFade);
        this.add(this.copyMinTurn);
        this.add(this.copyTurnFade);
        this.add(this.copyShadows);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeGeometry(GeometryTarget target, ModifierEnv env)
    {
        this.dissolveCopy(target, env);

        float strength = this.strengthAt(env);
        PieceReach reach = strength <= 0F ? null : PieceReach.of(this, env, target.prefix(), this.separateBones.get());

        if (reach == null || reach.isNone())
        {
            return;
        }

        target.table().contribute(this.instanceId.get(), this.effect(target.prefix(), env, reach, strength), reach);
    }

    /** A copy loses blocks of all it shows, also where the smear does not reach: its limbs can be others. */
    private void dissolveCopy(GeometryTarget target, ModifierEnv env)
    {
        InstanceContext copy = env.instance().of(this.instanceId.get());
        float amount = copy == null || copy.getIndex() == 0 ? 0F : this.part(env, null, this.copyDissolve) * (float) copy.getT();

        /* The body parts of a framebuffer are in its image, which loses its own */
        if (amount > 0F && (target.prefix().isEmpty() || !env.framebufferBoundary()))
        {
            target.table().contribute(
                this.instanceId.get() + COPY, new SmearCopyDissolve(this.blocks(env, amount, 0F), this.stickBodyParts.get()), new PieceReach(1F, 0F, Map.of(), false)
            );
        }
    }

    /** @return the effect, with the limbs that have values of their own apart */
    private GeometryEffect effect(String prefix, ModifierEnv env, PieceReach reach, float strength)
    {
        MotionSettings motion = this.motion(env);
        MotionEntry entry = this.entry(env);
        SmearEffect all = this.effect(env, null, motion, strength, entry);
        Map<String, SmearEffect> limbs = this.byLimb(prefix, env, reach, all, (limb) -> this.effect(env, limb, motion, strength, entry));

        return limbs.isEmpty() ? all : new SmearByLimb(all, limbs);
    }

    /** @param limb the target id of the limb whose values are read, or {@code null} for the ones of the modifier */
    private SmearEffect effect(ModifierEnv env, String limb, MotionSettings motion, float strength, MotionEntry entry)
    {
        return new SmearEffect(
            motion,
            SmearMode.fromId(this.mode.get()),
            this.positive(env, limb, this.amount),
            this.positive(env, limb, this.maxLength),
            this.part(env, limb, this.lead),
            this.part(env, limb, this.squash),
            this.noise(env),
            this.dissolve(env, limb),
            strength,
            entry,
            this.stickBodyParts.get()
        );
    }

    private MotionEntry entry(ModifierEnv env)
    {
        float ticks = Math.min(MAX_ENTRY, this.keyedFloat(env, "entry_time", this.entryTime.get()));

        return ticks > 0F ? new MotionEntry(ticks, this.activeFor(env, ticks)) : MotionEntry.NONE;
    }

    /** @return how long the modifier has been on without a stop, in ticks, looking back only as far as it matters */
    private float activeFor(ModifierEnv env, float ticks)
    {
        float on = 0F;

        for (int i = 1; i <= ENTRY_MOMENTS; i++)
        {
            float age = ticks * i / ENTRY_MOMENTS;

            if (this.isOn(env, age))
            {
                on = age;

                continue;
            }

            float off = age;

            for (int half = 0; half < ENTRY_HALVES; half++)
            {
                float middle = (on + off) * 0.5F;

                if (this.isOn(env, middle))
                {
                    on = middle;
                }
                else
                {
                    off = middle;
                }
            }

            return on;
        }

        return ticks;
    }

    private boolean isOn(ModifierEnv env, float age)
    {
        ModifierEnv then = env.withTick(env.tick() - age);

        return ModifierGate.open(this, then) && this.strengthAt(then) > 0F;
    }

    private SmearNoise noise(ModifierEnv env)
    {
        float noise = SmearMode.fromId(this.mode.get()) == SmearMode.CURVED ? this.keyedFloat(env, "noise", this.noise.get()) : 0F;

        return !(noise > 0F) ? SmearNoise.NONE : new SmearNoise(
            Math.min(1F, noise),
            new Vector3f(this.noiseSize(env, this.noiseScaleX), this.noiseSize(env, this.noiseScaleY), this.noiseSize(env, this.noiseScaleZ)),
            this.seed(env)
        );
    }

    /** @return in blocks */
    private float noiseSize(ModifierEnv env, ValueFloat texels)
    {
        return Math.max(MIN_NOISE_SCALE, this.value(env, null, texels)) / 16F;
    }

    private SmearDissolve dissolve(ModifierEnv env, String limb)
    {
        float dissolve = this.part(env, limb, this.dissolve);

        return !(dissolve > 0F) ? SmearDissolve.NONE : this.blocks(env, dissolve, this.part(env, limb, this.dissolveStart));
    }

    private SmearDissolve blocks(ModifierEnv env, float amount, float start)
    {
        return new SmearDissolve(amount, start, Math.max(1F, Math.min(MAX_BLOCK_SIZE, this.keyedFloat(env, "block_size", this.blockSize.get()))), this.seed(env), SmearPattern.of(
            this.axes(env, this.dissolvePositionX, this.dissolvePositionY, this.dissolvePositionZ),
            this.axes(env, this.dissolveRotationX, this.dissolveRotationY, this.dissolveRotationZ),
            this.axes(env, this.dissolveScaleX, this.dissolveScaleY, this.dissolveScaleZ),
            this.axes(env, this.dissolveStaggerX, this.dissolveStaggerY, this.dissolveStaggerZ),
            this.dissolveAutoStagger.get()
        ));
    }

    private Vector3f axes(ModifierEnv env, ValueFloat x, ValueFloat y, ValueFloat z)
    {
        return new Vector3f(this.value(env, null, x), this.value(env, null, y), this.value(env, null, z));
    }

    /** Which pattern the noise and the dissolve have. */
    private int seed(ModifierEnv env)
    {
        return Math.round(this.keyedFloat(env, "seed", this.seed.get()));
    }

    @Override
    public Modifier modifier()
    {
        return this;
    }

    @Override
    public List<ValueStringKeys> otherLimbs()
    {
        return List.of(this.copyLimbs);
    }

    @Override
    public boolean copiesBodyParts(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.targetFilter.includeBodyParts.get();
    }

    /** One change of the smear reaches all of them at once. */
    @Override
    public boolean laterUsesCopyTime(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return false;
    }

    @Override
    public ModifierScope scope(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.copyLimbs.get().isEmpty() ? ModifierScopeWeights.scope(context, maps, this.instanceId.get(), tick, this.targetFilter) : ModifierScope.LIMB;
    }

    @Override
    public Map<String, Float> limbs(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        Set<String> own = this.copyLimbs.get();

        return own.isEmpty() ? CopyReach.chosen(this, context, maps, tick) : own.stream().collect(Collectors.toMap((limb) -> limb, (limb) -> 1F));
    }

    @Override
    public boolean takesLimbsWhole()
    {
        return true;
    }

    /** With a direction by hand nothing looks at the motion. */
    @Override
    public boolean measuresLimbs(ModifierKeyframeMaps maps)
    {
        return !this.manual.get() && !this.isMuted() && (this.copyHideStill.get() || this.mayAct(maps, "copy_max_separation", this.copyMaxSeparation));
    }

    /** A rule can also bring copies in, and then the smear asks for the poses. */
    @Override
    public boolean keepsLimbs(ModifierKeyframeMaps maps)
    {
        return this.copies.get() > 0 && this.measuresLimbs(maps);
    }

    /** Whether what the copies show is told by a tolerance of their own. */
    public boolean usesCopyTolerance()
    {
        return this.copyOwnTolerance.get() && this.copyHideStill.get() && !this.manual.get();
    }

    /** Off the ones that stand still, by the same tolerance the smear has or by one of their own. */
    @Override
    public MotionSettings moves(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        if (!this.copyHideStill.get() || this.manual.get() || this.isMuted())
        {
            return null;
        }

        ModifierEnv env = this.copiesEnv(ordered, context, maps, tick);
        MotionSettings motion = this.motion(env);

        return this.copyOwnTolerance.get()
            ? motion.withTolerance(this.tolerance(env, this.copyToleranceBy, this.copyMinSpeed, this.copySpeedFade, this.copyMinTurn, this.copyTurnFade))
            : motion;
    }

    @Override
    public Vector3d lastSize(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.sizeAt(this.copiesEnv(ordered, context, maps, tick));
    }

    /** @return the size of the last copy on each axis */
    private Vector3d sizeAt(ModifierEnv env)
    {
        return new Vector3d(this.positive(env, null, this.copyScaleX), this.positive(env, null, this.copyScaleY), this.positive(env, null, this.copyScaleZ));
    }

    @Override
    public MotionFrame measuredFrame()
    {
        return MotionFrame.fromId(this.motion.get());
    }

    @Override
    public double cutDistance()
    {
        return this.cutDistance.get();
    }

    private int copiesAt(ModifierKeyframeMaps maps)
    {
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();
        String id = this.instanceId.get();
        int stored = this.copies.get();

        return overrides != null && overrides.has(id, "copies") ? (int) Math.round(overrides.apply(id, "copies", ExposedVariable.ValueType.INT, stored)) : stored;
    }

    /**
     * The copies are spread evenly from the form to the last one, which is past the end of the smear of the form. They cannot start at that end: in a fast turn the smear stops long before
     * the whole way, and there would be a hole.
     *
     * @return ticks from the form to the first copy, and from one copy to the next
     */
    private float copyDelay(ModifierEnv env, int copies, float window)
    {
        float reach = this.positive(env, null, this.copyReach);

        return (reach + this.smearBehind(env) * Math.min(1F, reach)) * window / Math.max(1, copies);
    }

    /** @return how much of its whole way the smear of the form takes behind it. One that is longer than that is only longer for a while, and the last copy does not wait for it */
    private float smearBehind(ModifierEnv env)
    {
        return this.part(env, null, this.amount) * (1F - this.part(env, null, this.lead));
    }

    /** @return how strong all the copies are, 0 to 1: they come in with the smear when it is switched on */
    private float copiesStrength(ModifierEnv env)
    {
        if (!ModifierGate.open(this, env))
        {
            return 0F;
        }

        return this.strengthAt(env) * this.entry(env).share(Float.MAX_VALUE);
    }

    private ModifierEnv copiesEnv(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        /* The keyed values read the time of the Steps above, as the ones of a Trail do */
        return new ModifierEnv(ModifierTimeline.of(ordered, context, maps).timeOf(TimeTarget.ANY, tick, this), context, maps, InstanceContext.ROOT);
    }

    @Override
    public boolean drawsCopies(List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        return this.copiesAt(maps) > 0 && this.copiesStrength(this.copiesEnv(ordered, context, maps, tick)) > 0F;
    }

    private SmearCopyPlan.Pace paceOf(CopyEnvironment environment)
    {
        CopyPace pace = environment == null ? null : environment.pace();

        return pace == null ? null : (from, to) -> pace.fastest(this, from, to);
    }

    @Override
    public CopyNesting.Level level(
        List<Modifier> ordered, ModifierKeyframeContext context, ModifierKeyframeMaps maps, double firstTick, float tick, boolean allowDistance, CopyEnvironment environment
    )
    {
        ModifierEnv env = this.copiesEnv(ordered, context, maps, tick);
        MotionSettings motion = this.motion(env);
        Vector3f way = motion.manual();
        int copies = Math.max(0, this.copiesAt(maps));
        SmearCopyPlan plan = new SmearCopyPlan(
            copies,
            this.copyDelay(env, copies, motion.reach()),
            1F + this.smearBehind(env),
            this.keyedFloat(env, "copy_opacity", this.copyOpacity.get()),
            this.sizeAt(env),
            this.copiesStrength(env),
            this.copyHideStill.get(),
            this.copyShadows.get(),
            this.keyedFloat(env, "copy_max_separation", this.copyMaxSeparation.get()),
            way == null ? this.measuredFrame() : MotionFrame.WORLD
        );
        Set<String> limbs = this.scope(context, maps, env.tick()) == ModifierScope.LIMB ? this.limbs(context, maps, env.tick()).keySet() : null;

        if (limbs != null && environment != null && environment.form() != null)
        {
            limbs = CopyReach.outermost(environment.form(), limbs, environment.bones());
        }

        return way == null
            ? plan.inTime(this.instanceId.get(), firstTick, limbs, environment == null || environment.axes() == null ? null : environment.axes().travel(this), this.paceOf(environment))
            : plan.byHand(this.instanceId.get(), way, this.manualWorld.get(), environment == null ? null : environment.form(), limbs);
    }
}
