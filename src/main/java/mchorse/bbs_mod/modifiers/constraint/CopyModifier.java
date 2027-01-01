package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

/** What the three constraints that copy something from a target have. */
public abstract class CopyModifier extends ConstraintModifier
{
    /** Whether the target is read as what it is by itself, and not as it is in the scene. */
    public final ValueBoolean targetLocal = new ValueBoolean("target_local", false);
    public final ValueBoolean ownLocal = new ValueBoolean("own_local", false);
    /** The id of a {@link CopyMix}. */
    public final ValueString mix = new ValueString("mix", CopyMix.REPLACE.id);
    public final ValueBoolean x = new ValueBoolean("x", true);
    public final ValueBoolean y = new ValueBoolean("y", true);
    public final ValueBoolean z = new ValueBoolean("z", true);
    public final ValueBoolean invertX = new ValueBoolean("invert_x", false);
    public final ValueBoolean invertY = new ValueBoolean("invert_y", false);
    public final ValueBoolean invertZ = new ValueBoolean("invert_z", false);
    public final ValueFloat offsetX = new ValueFloat("offset_x", 0F);
    public final ValueFloat offsetY = new ValueFloat("offset_y", 0F);
    public final ValueFloat offsetZ = new ValueFloat("offset_z", 0F);

    protected CopyModifier()
    {
        this.add(this.targetLocal);
        this.add(this.ownLocal);
        this.add(this.mix);
        this.add(this.x);
        this.add(this.y);
        this.add(this.z);
        this.add(this.invertX);
        this.add(this.invertY);
        this.add(this.invertZ);
        this.add(this.offsetX);
        this.add(this.offsetY);
        this.add(this.offsetZ);
    }

    public abstract CopyKind getKind();

    public CopyMix getMix()
    {
        return this.getKind().getMix(this.mix.get());
    }

    protected boolean isEven()
    {
        return false;
    }

    @Override
    public boolean needsPath()
    {
        return false;
    }

    @Override
    protected boolean places()
    {
        return this.getKind() == CopyKind.LOCATION;
    }

    @Override
    protected ConstraintGoal goal(ModifierEnv env)
    {
        return new CopyGoal(
            this.getKind(), this.getMix(), this.targetLocal.get(), this.ownLocal.get(),
            new CopyAxes(this.x.get(), this.y.get(), this.z.get()),
            new CopyAxes(this.invertX.get(), this.invertY.get(), this.invertZ.get()),
            new Vector3f(this.keyed(env, this.offsetX), this.keyed(env, this.offsetY), this.keyed(env, this.offsetZ)),
            this.isEven(),
            this.getAlong(env)
        );
    }

    /** How far along the bone of the target the place is that it copies. */
    protected float getAlong(ModifierEnv env)
    {
        return 0F;
    }

    protected final float keyed(ModifierEnv env, ValueFloat value)
    {
        return this.keyedFloat(env, value.getId(), value.get());
    }
}
