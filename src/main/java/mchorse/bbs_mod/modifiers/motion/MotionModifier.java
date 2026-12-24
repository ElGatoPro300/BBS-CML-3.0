package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

/** What the modifiers that follow the motion of a form share: how they look at it, and the way by hand. */
public abstract class MotionModifier extends Modifier
{
    public static final float MAX_WINDOW = 40F;

    /** How far back it looks, in ticks. */
    public final ValueFloat window;
    /** What the tolerance looks at ({@link MotionTolerance.By}). Stored, not keyed. */
    public final ValueString toleranceBy = new ValueString("tolerance_by", MotionTolerance.By.SPEED.id);
    /** The speed it starts at, a little over a sprint, and how much more it needs to be complete; blocks per tick. */
    public final ValueFloat minSpeed = new ValueFloat("min_speed", 0.3F, 0F, 100F);
    public final ValueFloat speedFade = new ValueFloat("speed_fade", 0.2F, 0F, 100F);
    /** The rotation it starts at, and how much more it needs to be complete; degrees per tick. */
    public final ValueFloat minTurn = new ValueFloat("min_turn", 10F, 0F, 360F);
    public final ValueFloat turnFade = new ValueFloat("turn_fade", 10F, 0F, 360F);
    /** Which motion counts ({@link MotionFrame}). Stored, not keyed. */
    public final ValueString motion = new ValueString("motion", MotionFrame.WORLD.id);
    /** A step longer than this (blocks in a tick) is a teleport or a cut; 0 is off. Stored, not keyed. */
    public final ValueFloat cutDistance = new ValueFloat("cut_distance", 8F, 0F, 100000F);
    /** Whether the way is the one by hand and not the motion. Stored, not keyed. */
    public final ValueBoolean manual = new ValueBoolean("manual", false);
    /** What is left behind, by hand, in blocks. */
    public final ValueFloat manualX = new ValueFloat("manual_x", 0F);
    public final ValueFloat manualY = new ValueFloat("manual_y", 0F);
    public final ValueFloat manualZ = new ValueFloat("manual_z", 0F);
    /** Whether that way is of the world; if not it turns with the form. Stored, not keyed. */
    public final ValueBoolean manualWorld = new ValueBoolean("manual_world", false);
    /** Limb scope: each bone goes by itself, not as one piece with the limb it hangs from. Stored, not keyed. */
    public final ValueBoolean separateBones = new ValueBoolean("separate_bones", false);

    protected MotionModifier(float defaultWindow)
    {
        this.window = new ValueFloat("window", defaultWindow, 0F, MAX_WINDOW);

        this.add(this.window);
        this.add(this.toleranceBy);
        this.add(this.minSpeed);
        this.add(this.speedFade);
        this.add(this.minTurn);
        this.add(this.turnFade);
        this.add(this.motion);
        this.add(this.cutDistance);
        this.add(this.manual);
        this.add(this.manualX);
        this.add(this.manualY);
        this.add(this.manualZ);
        this.add(this.manualWorld);
        this.add(this.separateBones);
    }

    /** How it looks at the motion at the tick of the evaluation. */
    protected MotionSettings motion(ModifierEnv env)
    {
        Vector3f manual = !this.manual.get() ? null : new Vector3f(
            this.keyedFloat(env, "manual_x", this.manualX.get()),
            this.keyedFloat(env, "manual_y", this.manualY.get()),
            this.keyedFloat(env, "manual_z", this.manualZ.get())
        );

        return new MotionSettings(
            Math.min(MAX_WINDOW, this.keyedFloat(env, "window", this.window.get())),
            MotionFrame.fromId(this.motion.get()),
            this.cutDistance.get(),
            this.tolerance(env),
            manual,
            this.manualWorld.get()
        );
    }

    private MotionTolerance tolerance(ModifierEnv env)
    {
        return new MotionTolerance(
            MotionTolerance.By.fromId(this.toleranceBy.get()),
            this.keyedFloat(env, "min_speed", this.minSpeed.get()),
            this.keyedFloat(env, "speed_fade", this.speedFade.get()),
            this.keyedFloat(env, "min_turn", this.minTurn.get()),
            this.keyedFloat(env, "turn_fade", this.turnFade.get())
        );
    }
}
