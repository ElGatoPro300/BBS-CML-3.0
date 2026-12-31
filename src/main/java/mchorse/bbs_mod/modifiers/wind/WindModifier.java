package mchorse.bbs_mod.modifiers.wind;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.FollowsMotion;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

/** The wind bends the form, or some of its limbs, without any bones: what is held stays still, and the rest sways. */
public class WindModifier extends Modifier implements IGeometryModifier, FollowsMotion
{
    public static final Link ID = Link.bbs("wind");

    public static final float MAX_STRENGTH = 180F;
    public static final float MAX_SPEED = 10F;

    /** How much the end leans, in degrees. */
    public final ValueFloat strength = new ValueFloat("strength", 20F, 0F, MAX_STRENGTH);
    /** Where it blows to, in degrees: 0 is south, 90 west. */
    public final ValueFloat direction = new ValueFloat("direction", 0F);
    /** Sways per second. */
    public final ValueFloat speed = new ValueFloat("speed", 0.5F, 0F, MAX_SPEED);
    public final ValueFloat gusts = new ValueFloat("gusts", 0.5F, 0F, 1F);
    /** From which part of its height on it moves. */
    public final ValueFloat height = new ValueFloat("height", 0F, 0F, 1F);
    /** Form scope: its top stays still, not its bottom. Stored, not keyed. */
    public final ValueBoolean hangs = new ValueBoolean("hangs", false);

    public WindModifier()
    {
        this.add(this.strength);
        this.add(this.direction);
        this.add(this.speed);
        this.add(this.gusts);
        this.add(this.height);
        this.add(this.hangs);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeGeometry(GeometryTarget target, ModifierEnv env)
    {
        float strength = this.strengthAt(env) * Math.min(MAX_STRENGTH, this.keyedFloat(env, "strength", this.strength.get()));

        if (!(strength > 0F))
        {
            return;
        }

        PieceReach reach = PieceReach.of(this, env, target.prefix(), false).together(this, !target.prefix().isEmpty());

        if (!reach.isNone())
        {
            target.table().contribute(this.instanceId.get(), this.effect(env, strength), reach);
        }
    }

    private WindEffect effect(ModifierEnv env, float strength)
    {
        WindField field = WindField.of(
            this.keyedFloat(env, "direction", this.direction.get()),
            this.keyedFloat(env, "speed", this.speed.get()),
            this.keyedFloat(env, "gusts", this.gusts.get())
        );
        float height = Math.max(0F, Math.min(1F, this.keyedFloat(env, "height", this.height.get())));

        return new WindEffect(field, (float) Math.toRadians(strength), height, this.hangs.get(), env.tick(), false);
    }
}
