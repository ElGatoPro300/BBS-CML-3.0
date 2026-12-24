package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** Smear Frames: what moves fast is stretched back along the way it came, as the smears drawn by hand do. */
public class SmearModifier extends MotionModifier implements IGeometryModifier
{
    public static final Link ID = Link.bbs("smear_frames");
    public static final float DEFAULT_WINDOW = 2F;

    /** Times the way the piece made in the window. */
    public final ValueFloat amount = new ValueFloat("amount", 1F, 0F, 100F);
    /** Blocks; 0 is no limit. */
    public final ValueFloat maxLength = new ValueFloat("max_length", 2F, 0F, 1000F);
    /** 0 leaves it all behind, 1 puts it all in front. */
    public final ValueFloat lead = new ValueFloat("lead", 0F, 0F, 1F);
    /** How much it gets thinner to keep its volume. */
    public final ValueFloat squash = new ValueFloat("squash", 0F, 0F, 1F);

    public SmearModifier()
    {
        super(DEFAULT_WINDOW);

        this.add(this.amount);
        this.add(this.maxLength);
        this.add(this.lead);
        this.add(this.squash);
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
            this.keyedFloat(env, "amount", this.amount.get()),
            this.keyedFloat(env, "max_length", this.maxLength.get()),
            this.keyedFloat(env, "lead", this.lead.get()),
            this.keyedFloat(env, "squash", this.squash.get()),
            strength
        ), reach);
    }
}
