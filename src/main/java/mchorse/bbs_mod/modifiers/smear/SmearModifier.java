package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryEffect;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.motion.MotionEntry;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.runtime.ModifierGate;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import java.util.HashMap;
import java.util.Map;

/** Smear Frames: what moves fast is stretched back along the way it came, as the smears drawn by hand do. */
public class SmearModifier extends MotionModifier implements IGeometryModifier
{
    public static final Link ID = Link.bbs("smear_frames");
    public static final float DEFAULT_WINDOW = 2F;
    public static final float MIN_NOISE_SCALE = 0.25F;
    public static final float MAX_BLOCK_SIZE = 64F;
    public static final float MAX_SEED = 1000000F;
    public static final float MAX_ENTRY = 40F;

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
    public final ValueFloat noiseScale = new ValueFloat("noise_scale", 2F, MIN_NOISE_SCALE, 256F);
    /** How much is gone at the end of it, how far from the leading side that starts, and the side of the blocks in texels. */
    public final ValueFloat dissolve = new ValueFloat("dissolve", 0F, 0F, 1F);
    public final ValueFloat dissolveStart = new ValueFloat("dissolve_start", 0F, 0F, 1F);
    public final ValueFloat blockSize = new ValueFloat("block_size", 1F, 1F, MAX_BLOCK_SIZE);
    public final ValueFloat seed = new ValueFloat("seed", 0F, 0F, MAX_SEED);
    /** Whether the body parts that are over the surface go as the surface they hang from does, in every scope and with its very same pattern. Stored, not keyed. */
    public final ValueBoolean stickBodyParts = new ValueBoolean("stick_body_parts", true);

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
        this.add(this.noiseScale);
        this.add(this.dissolve);
        this.add(this.dissolveStart);
        this.add(this.blockSize);
        this.add(this.seed);
        this.add(this.stickBodyParts);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeGeometry(GeometryTarget target, ModifierEnv env)
    {
        float strength = this.strengthAt(env);
        PieceReach reach = strength <= 0F ? null : PieceReach.of(this, env, target.prefix(), this.separateBones.get());

        if (reach == null || reach.isNone())
        {
            return;
        }

        target.table().contribute(this.instanceId.get(), this.effect(target.prefix(), env, reach, strength), reach);
    }

    /** @return the effect, with the limbs that have values of their own apart */
    private GeometryEffect effect(String prefix, ModifierEnv env, PieceReach reach, float strength)
    {
        MotionSettings motion = this.motion(env);
        MotionEntry entry = this.entry(env);
        SmearEffect all = this.effect(env, null, motion, strength, entry);
        ModifierOverrides overrides = env.overrides();

        if (overrides == null || overrides.isEmpty())
        {
            return all;
        }

        Map<String, SmearEffect> limbs = new HashMap<>();

        for (String bone : reach.limbs().keySet())
        {
            limbs.put(bone, this.effect(env, prefix + LimbTarget.LIMB_SEGMENT + "/" + bone, motion, strength, entry));
        }

        if (reach.self() > 0F)
        {
            limbs.put(LimbTarget.SELF_SEGMENT, this.effect(env, prefix + LimbTarget.SELF_SEGMENT, motion, strength, entry));
        }

        limbs.values().removeIf(all::equals);

        return limbs.isEmpty() ? all : new SmearByLimb(all, Map.copyOf(limbs));
    }

    /** @param limb the target id of the limb whose values are read, or {@code null} for the ones of the modifier */
    private SmearEffect effect(ModifierEnv env, String limb, MotionSettings motion, float strength, MotionEntry entry)
    {
        return new SmearEffect(
            motion,
            SmearMode.fromId(this.mode.get()),
            Math.max(0F, this.value(env, limb, this.amount)),
            Math.max(0F, this.value(env, limb, this.maxLength)),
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

    /** One of {@link SmearVariables#LIMB}: what the modifier has, and what the rules make of it on a limb. */
    private float value(ModifierEnv env, String limb, ValueFloat param)
    {
        float value = this.keyedFloat(env, param.getId(), param.get());

        return limb == null ? value : ModifierTargetOverrides.applyLimb(env.maps(), this.instanceId.get(), limb, param.getId(), value);
    }

    private float part(ModifierEnv env, String limb, ValueFloat param)
    {
        return Math.max(0F, Math.min(1F, this.value(env, limb, param)));
    }

    private SmearNoise noise(ModifierEnv env)
    {
        float noise = SmearMode.fromId(this.mode.get()) == SmearMode.CURVED ? this.keyedFloat(env, "noise", this.noise.get()) : 0F;

        return !(noise > 0F) ? SmearNoise.NONE : new SmearNoise(
            Math.min(1F, noise),
            Math.max(MIN_NOISE_SCALE, this.keyedFloat(env, "noise_scale", this.noiseScale.get())) / 16F,
            this.pattern(env)
        );
    }

    private SmearDissolve dissolve(ModifierEnv env, String limb)
    {
        float dissolve = this.part(env, limb, this.dissolve);

        return !(dissolve > 0F) ? SmearDissolve.NONE : new SmearDissolve(
            dissolve,
            this.part(env, limb, this.dissolveStart),
            Math.max(1F, Math.min(MAX_BLOCK_SIZE, this.keyedFloat(env, "block_size", this.blockSize.get()))),
            this.pattern(env)
        );
    }

    /** Which pattern the noise and the dissolve have. */
    private int pattern(ModifierEnv env)
    {
        return Math.round(this.keyedFloat(env, "seed", this.seed.get()));
    }
}
