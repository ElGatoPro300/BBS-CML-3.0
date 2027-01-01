package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

/** Bends a chain of bones along a path, from the last bone of the chain. */
public class SplineIkModifier extends ConstraintModifier
{
    public static final Link ID = Link.bbs("spline_ik");

    /** How many bones, as in the IK chains: 0 goes up to the first one. */
    public final ValueInt chainLength = new ValueInt("chain_length", 3, 0, 256);
    public final ValueBoolean keepPlace = new ValueBoolean("keep_place", false);
    public final ValueBoolean stretch = new ValueBoolean("stretch", false);
    /** Of a chain that is stretched: every bone covers as much of the path. */
    public final ValueBoolean even = new ValueBoolean("even", false);
    /** The id of a {@link SplineThickness}, of a chain that is stretched. */
    public final ValueString thickness = new ValueString("thickness", SplineThickness.SAME.id);
    public final ValueBoolean pointSize = new ValueBoolean("point_size", false);
    public final ValueFloat twist = new ValueFloat("twist", 0F);

    public SplineIkModifier()
    {
        /* There is nothing in it for a whole form */
        this.targetFilter.scope.set(ModifierScope.LIMB.id);

        this.add(this.chainLength);
        this.add(this.keepPlace);
        this.add(this.stretch);
        this.add(this.even);
        this.add(this.thickness);
        this.add(this.pointSize);
        this.add(this.twist);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    protected boolean places()
    {
        return false;
    }

    @Override
    protected ConstraintGoal goal(ModifierEnv env)
    {
        return new SplineIkGoal(
            this.chainLength.get(),
            this.keyedFlag(env, "keep_place", this.keepPlace.get()),
            this.keyedFlag(env, "stretch", this.stretch.get()),
            this.keyedFlag(env, "point_size", this.pointSize.get()),
            this.keyedFloat(env, "twist", this.twist.get()),
            this.keyedFlag(env, "even", this.even.get()),
            SplineThickness.of(this.thickness.get())
        );
    }
}
