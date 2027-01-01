package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

/** Turns something to a target, whatever it is. */
public class LookAtModifier extends ConstraintModifier
{
    public static final Link ID = Link.bbs("look_at");

    /** The id of a {@link LookAtWay}. */
    public final ValueString way = new ValueString("way", LookAtWay.UP.id);
    /** Whether it looks with what points to its target at rest, and not with a side: nothing moves until the target does. For a bone of the same model. */
    public final ValueBoolean rest = new ValueBoolean("rest", false);
    public final ValueFloat forward = axis("forward", ConstraintAxis.Z);
    public final ValueFloat up = axis("up", ConstraintAxis.Y);
    public final ValueFloat axis = axis("axis", ConstraintAxis.Y);
    public final ValueFloat limit = new ValueFloat("limit", 180F, 0F, 180F);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);
    public final ValueFloat along = new ValueFloat(ALONG, 0F, 0F, 1F);
    public final ValueFloat travel = new ValueFloat("travel", 3F, 0F, 64F);
    public final ValueFloat minX = new ValueFloat("min_x", -1F, -64F, 64F);
    public final ValueFloat maxX = new ValueFloat("max_x", 1F, -64F, 64F);
    public final ValueFloat minY = new ValueFloat("min_y", -1F, -64F, 64F);
    public final ValueFloat maxY = new ValueFloat("max_y", 1F, -64F, 64F);

    private static ValueFloat axis(String id, ConstraintAxis axis)
    {
        return new ValueFloat(id, (float) axis.ordinal(), 0F, ConstraintAxis.values().length - 1F);
    }

    public LookAtModifier()
    {
        this.add(this.way);
        this.add(this.rest);
        this.add(this.forward);
        this.add(this.up);
        this.add(this.axis);
        this.add(this.limit);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
        this.add(this.along);
        this.add(this.travel);
        this.add(this.minX);
        this.add(this.maxX);
        this.add(this.minY);
        this.add(this.maxY);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    public LookAtWay getWay()
    {
        return LookAtWay.of(this.way.get());
    }

    @Override
    public boolean needsPath()
    {
        return false;
    }

    @Override
    protected boolean places()
    {
        return this.getWay() == LookAtWay.SLIDE;
    }

    @Override
    protected ConstraintGoal goal(ModifierEnv env)
    {
        return new LookAtGoal(
            this.getWay(), this.rest.get(),
            ConstraintAxis.at(this.forward.get()), ConstraintAxis.at(this.up.get()), ConstraintAxis.at(this.axis.get()),
            this.keyed(env, this.limit),
            new Vector3f(this.keyed(env, this.offsetX), this.keyed(env, this.offsetY), this.keyed(env, this.offsetZ)),
            new LookAtGoal.Slide(this.keyed(env, this.travel), this.keyed(env, this.minX), this.keyed(env, this.maxX), this.keyed(env, this.minY), this.keyed(env, this.maxY)),
            this.keyed(env, this.along)
        );
    }

    private float keyed(ModifierEnv env, ValueFloat value)
    {
        return this.keyedFloat(env, value.getId(), value.get());
    }
}
