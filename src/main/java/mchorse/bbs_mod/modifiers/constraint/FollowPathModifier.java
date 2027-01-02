package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

/** Takes a form along a path. */
public class FollowPathModifier extends ConstraintModifier
{
    public static final Link ID = Link.bbs("follow_path");

    /** From 0 to 1 of the path; past 1 it goes around again on a closed one. */
    public final ValueFloat progress = new ValueFloat("progress", 0F);
    /** The same in blocks from the start of the path, which its length does not change. */
    public final ValueFloat distance = new ValueFloat("distance", 0F);
    /** Which one of the two it advances by. */
    public final ValueBoolean byDistance = new ValueBoolean("by_distance", false);
    public final ValueBoolean follow = new ValueBoolean("follow", true);
    public final ValueFloat forward = new ValueFloat("forward", (float) ConstraintAxis.Z.ordinal(), 0F, ConstraintAxis.values().length - 1F);
    public final ValueFloat up = new ValueFloat("up", (float) ConstraintAxis.Y.ordinal(), 0F, ConstraintAxis.values().length - 1F);
    public final ValueBoolean pointSize = new ValueBoolean("point_size", false);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);

    public FollowPathModifier()
    {
        this.add(this.progress);
        this.add(this.distance);
        this.add(this.byDistance);
        this.add(this.follow);
        this.add(this.forward);
        this.add(this.up);
        this.add(this.pointSize);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    /** The parameter it advances by. */
    public String getAdvance()
    {
        return this.byDistance.get() ? this.distance.getId() : this.progress.getId();
    }

    @Override
    protected boolean places()
    {
        return true;
    }

    @Override
    protected ConstraintGoal goal(ModifierEnv env)
    {
        ValueFloat along = this.byDistance.get() ? this.distance : this.progress;

        return new FollowPathGoal(
            this.keyedFloat(env, along.getId(), along.get()),
            this.byDistance.get(),
            this.keyedFlag(env, "follow", this.follow.get()),
            ConstraintAxis.getTurn(ConstraintAxis.at(this.forward.get()), ConstraintAxis.at(this.up.get())),
            this.keyedFlag(env, "point_size", this.pointSize.get()),
            new Vector3f(this.keyedFloat(env, "offset_x", this.offsetX.get()), this.keyedFloat(env, "offset_y", this.offsetY.get()), this.keyedFloat(env, "offset_z", this.offsetZ.get()))
        );
    }
}
