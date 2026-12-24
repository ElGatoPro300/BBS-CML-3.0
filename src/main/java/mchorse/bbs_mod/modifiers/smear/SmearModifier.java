package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Smear Frames: what moves fast is stretched back along the way it came, as the smears drawn by hand do. */
public class SmearModifier extends MotionModifier implements IGeometryModifier
{
    public static final Link ID = Link.bbs("smear_frames");
    public static final float DEFAULT_WINDOW = 2F;
    public static final float MIN_NOISE_SCALE = 0.25F;
    public static final float MAX_BLOCK_SIZE = 64F;
    public static final float MAX_SEED = 1000000F;

    /** How it is stretched ({@link SmearMode}). Stored, not keyed. */
    public final ValueString mode = new ValueString("mode", SmearMode.SIMPLE.id);
    /** Times the way the piece made in the window. */
    public final ValueFloat amount = new ValueFloat("amount", 1F, 0F, 100F);
    /** Blocks; 0 is no limit. */
    public final ValueFloat maxLength = new ValueFloat("max_length", 2F, 0F, 1000F);
    /** 0 leaves it all behind, 1 puts it all in front. */
    public final ValueFloat lead = new ValueFloat("lead", 0F, 0F, 1F);
    /** How much it gets thinner to keep its volume. */
    public final ValueFloat squash = new ValueFloat("squash", 0F, 0F, 1F);
    /** Curved: how much shorter some parts of its end are, and how wide they are in texels. */
    public final ValueFloat noise = new ValueFloat("noise", 0F, 0F, 1F);
    public final ValueFloat noiseScale = new ValueFloat("noise_scale", 2F, MIN_NOISE_SCALE, 256F);
    /** How much is gone at the end of it, how far from the leading side that starts, and the side of the blocks in texels. */
    public final ValueFloat dissolve = new ValueFloat("dissolve", 0F, 0F, 1F);
    public final ValueFloat dissolveStart = new ValueFloat("dissolve_start", 0F, 0F, 1F);
    public final ValueFloat blockSize = new ValueFloat("block_size", 1F, 1F, MAX_BLOCK_SIZE);
    public final ValueFloat seed = new ValueFloat("seed", 0F, 0F, MAX_SEED);

    public SmearModifier()
    {
        super(DEFAULT_WINDOW);

        this.add(this.mode);
        this.add(this.amount);
        this.add(this.maxLength);
        this.add(this.lead);
        this.add(this.squash);
        this.add(this.noise);
        this.add(this.noiseScale);
        this.add(this.dissolve);
        this.add(this.dissolveStart);
        this.add(this.blockSize);
        this.add(this.seed);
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

        target.table().contribute(this.instanceId.get(), new SmearEffect(
            this.motion(env),
            SmearMode.fromId(this.mode.get()),
            this.keyedFloat(env, "amount", this.amount.get()),
            this.keyedFloat(env, "max_length", this.maxLength.get()),
            this.keyedFloat(env, "lead", this.lead.get()),
            this.keyedFloat(env, "squash", this.squash.get()),
            this.noise(env),
            this.dissolve(env),
            strength
        ), reach);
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

    private SmearDissolve dissolve(ModifierEnv env)
    {
        float dissolve = this.keyedFloat(env, "dissolve", this.dissolve.get());

        return !(dissolve > 0F) ? SmearDissolve.NONE : new SmearDissolve(
            Math.min(1F, dissolve),
            Math.max(0F, Math.min(1F, this.keyedFloat(env, "dissolve_start", this.dissolveStart.get()))),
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
