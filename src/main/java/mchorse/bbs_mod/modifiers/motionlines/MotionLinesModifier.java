package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Motion Lines: streaks behind what moves fast, along the way it came. The form itself is left as it is. */
public class MotionLinesModifier extends MotionModifier implements IMotionLinesModifier
{
    public static final Link ID = Link.bbs("motion_lines");
    /** As the ropes: layer 1, so a colour made for the form does not reach them. */
    public static final RenderLayerSet DEFAULT_LAYERS = RenderLayerSet.of(1);
    public static final float DEFAULT_WINDOW = 4F;
    public static final float DEFAULT_MAX_LENGTH = 128F;
    public static final float MAX_COUNT = 1000F;
    public static final float MAX_SEED = 1000000F;

    /** The lines of each piece. A float for its keys; it is rounded when it is read. */
    public final ValueFloat count = new ValueFloat("count", 9F, 0F, MAX_COUNT);
    /** Times the way each one follows. */
    public final ValueFloat length = new ValueFloat("length", 1F, 0F, 100F);
    /** Blocks; 0 is no limit. */
    public final ValueFloat maxLength = new ValueFloat("max_length", DEFAULT_MAX_LENGTH, 0F, 1000F);
    public final ValueFloat lengthRandom = new ValueFloat("length_random", 0.5F, 0F, 1F);
    /** Blocks. */
    public final ValueFloat width = new ValueFloat("width", 0.03F, 0F, 100F);
    /** 0 keeps the width to the end, 1 ends in a point. */
    public final ValueFloat taper = new ValueFloat("taper", 1F, 0F, 1F);
    /** Times the box of the piece. */
    public final ValueFloat spread = new ValueFloat("spread", 1F, 0F, 100F);
    /** Blocks between the form and the start of a line. */
    public final ValueFloat gap = new ValueFloat("gap", 0F, 0F, 1000F);
    public final ValueFloat startColorR = new ValueFloat("start_color_r", 1F, 0F, 1F);
    public final ValueFloat startColorG = new ValueFloat("start_color_g", 1F, 0F, 1F);
    public final ValueFloat startColorB = new ValueFloat("start_color_b", 1F, 0F, 1F);
    public final ValueFloat startColorA = new ValueFloat("start_color_a", 1F, 0F, 1F);
    public final ValueFloat endColorR = new ValueFloat("end_color_r", 1F, 0F, 1F);
    public final ValueFloat endColorG = new ValueFloat("end_color_g", 1F, 0F, 1F);
    public final ValueFloat endColorB = new ValueFloat("end_color_b", 1F, 0F, 1F);
    public final ValueFloat endColorA = new ValueFloat("end_color_a", 0F, 0F, 1F);
    /** {@link MotionLinesColor}. Stored, not keyed. */
    public final ValueString colorSource = new ValueString("color_source", MotionLinesColor.OWN.id);
    /** Where each one starts and how long it is. */
    public final ValueFloat seed = new ValueFloat("seed", 0F, 0F, MAX_SEED);
    /** Whether the light of the place does not count. Stored, not keyed. */
    public final ValueBoolean luminous = new ValueBoolean("luminous", false);

    public MotionLinesModifier()
    {
        super(DEFAULT_WINDOW);

        this.renderLayers.included.redefineDefault(DEFAULT_LAYERS);

        this.add(this.count);
        this.add(this.length);
        this.add(this.maxLength);
        this.add(this.lengthRandom);
        this.add(this.width);
        this.add(this.taper);
        this.add(this.spread);
        this.add(this.gap);
        this.add(this.startColorR);
        this.add(this.startColorG);
        this.add(this.startColorB);
        this.add(this.startColorA);
        this.add(this.endColorR);
        this.add(this.endColorG);
        this.add(this.endColorB);
        this.add(this.endColorA);
        this.add(this.colorSource);
        this.add(this.seed);
        this.add(this.luminous);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeMotionLines(MotionLinesTarget target, ModifierEnv env)
    {
        float strength = this.strengthAt(env);
        PieceReach reach = strength <= 0F ? null : PieceReach.of(this, env, target.prefix(), this.separateBones.get());

        if (reach == null || reach.isNone())
        {
            return;
        }

        MotionLinesSettings settings = this.settings(env, strength);

        /* Nothing to see: the past is not kept for it */
        if (settings.count() > 0 && settings.length() > 0F && settings.width() > 0F && (settings.startColor() | settings.endColor()) >>> 24 != 0)
        {
            target.table().contribute(this.instanceId.get(), settings, reach, this.renderLayers.reach());
        }
    }

    private MotionLinesSettings settings(ModifierEnv env, float strength)
    {
        return new MotionLinesSettings(
            this.motion(env),
            Math.round(Math.min(MAX_COUNT, this.positive(env, this.count))),
            this.positive(env, this.length),
            this.positive(env, this.maxLength),
            this.part(env, this.lengthRandom),
            this.positive(env, this.width),
            this.part(env, this.taper),
            this.positive(env, this.spread),
            this.positive(env, this.gap),
            this.keyedColor(env.keyContext(), env.maps(), "start_color_", env.tick(), this.startColorR, this.startColorG, this.startColorB, this.startColorA),
            this.keyedColor(env.keyContext(), env.maps(), "end_color_", env.tick(), this.endColorR, this.endColorG, this.endColorB, this.endColorA),
            MotionLinesColor.fromId(this.colorSource.get()) == MotionLinesColor.TEXTURE,
            Math.round(this.keyedFloat(env, "seed", this.seed.get())),
            this.luminous.get(),
            Math.min(1F, strength)
        );
    }

    private float positive(ModifierEnv env, ValueFloat param)
    {
        return Math.max(0F, this.keyedFloat(env, param.getId(), param.get()));
    }

    private float part(ModifierEnv env, ValueFloat param)
    {
        return Math.min(1F, this.positive(env, param));
    }
}
