package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

import java.util.List;

/** Keeps the turn of some bones between some angles, whatever moves them: the pose, the IK, the physics or another constraint. */
public class LimitRotationModifier extends Modifier implements IConstraintModifier
{
    public static final Link ID = Link.bbs("limit_rotation");

    public final ValueBoolean limitX = new ValueBoolean("limit_x", false);
    public final ValueBoolean limitY = new ValueBoolean("limit_y", false);
    public final ValueBoolean limitZ = new ValueBoolean("limit_z", false);
    public final ValueFloat minX = angle("min_x", -180F);
    public final ValueFloat minY = angle("min_y", -180F);
    public final ValueFloat minZ = angle("min_z", -180F);
    public final ValueFloat maxX = angle("max_x", 180F);
    public final ValueFloat maxY = angle("max_y", 180F);
    public final ValueFloat maxZ = angle("max_z", 180F);

    /** The switch, the smallest and the largest angle of each axis. */
    public final List<ValueBoolean> limits = List.of(this.limitX, this.limitY, this.limitZ);
    public final List<ValueFloat> mins = List.of(this.minX, this.minY, this.minZ);
    public final List<ValueFloat> maxs = List.of(this.maxX, this.maxY, this.maxZ);

    /** Whether what is out of the limits goes to the one that is closest around the circle. The films of 3.0 need the other way, which is the one there was. */
    public final ValueBoolean closest = new ValueBoolean("closest", false);

    private static ValueFloat angle(String id, float value)
    {
        return new ValueFloat(id, value, -180F, 180F);
    }

    public LimitRotationModifier()
    {
        /* There is nothing in it for a whole form */
        this.targetFilter.scope.set(ModifierScope.LIMB.id);

        this.limits.forEach(this::add);
        this.mins.forEach(this::add);
        this.maxs.forEach(this::add);
        this.add(this.closest);
    }

    @Override
    public Link getType()
    {
        return ID;
    }

    @Override
    public void contributeConstraint(ConstraintSink sink, ModifierEnv env)
    {
        CopyAxes limited = new CopyAxes(this.isLimited(env, this.limitX), this.isLimited(env, this.limitY), this.isLimited(env, this.limitZ));

        if (limited.hasAny())
        {
            sink.contribute(this, "", "", this.strengthAt(env), false, new LimitRotationGoal(limited, this.getAngles(env, this.mins), this.getAngles(env, this.maxs), this.closest.get()));
        }
    }

    private boolean isLimited(ModifierEnv env, ValueBoolean limit)
    {
        return this.keyedFlag(env, limit.getId(), limit.get());
    }

    private Vector3f getAngles(ModifierEnv env, List<ValueFloat> values)
    {
        Vector3f angles = new Vector3f();

        for (int i = 0; i < 3; i++)
        {
            angles.setComponent(i, this.keyedFloat(env, values.get(i).getId(), values.get(i).get()));
        }

        return angles;
    }
}
