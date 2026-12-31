package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** What the modifiers that follow the motion of a form share: how they look at it, and the way by hand. */
public abstract class MotionModifier extends Modifier implements FollowsMotion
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
            this.tolerance(env, this.toleranceBy, this.minSpeed, this.speedFade, this.minTurn, this.turnFade),
            manual,
            this.manualWorld.get()
        );
    }

    /**
     * What each limb that was chosen has when a rule gives it a value of its own.
     *
     * @param prefix the body-part chain from the owner of the stack to the form being drawn
     * @param all    what the modifier has, for the rest
     * @param own    reads it for the target id of a limb ({@link #value})
     * @return by the name of the limb, only the ones that are not as the modifier
     */
    protected final <T> Map<String, T> byLimb(String prefix, ModifierEnv env, PieceReach reach, T all, Function<String, T> own)
    {
        ModifierOverrides overrides = env.overrides();

        if (overrides == null || overrides.isEmpty())
        {
            return Map.of();
        }

        Map<String, T> limbs = new HashMap<>();

        for (String bone : reach.limbs().keySet())
        {
            limbs.put(bone, own.apply(prefix + LimbTarget.LIMB_SEGMENT + "/" + bone));
        }

        if (reach.self() > 0F)
        {
            limbs.put(LimbTarget.SELF_SEGMENT, own.apply(prefix + LimbTarget.SELF_SEGMENT));
        }

        limbs.values().removeIf(all::equals);

        return Map.copyOf(limbs);
    }

    /**
     * A parameter that a limb can have of its own: what the modifier has, and what the rules make of it there.
     *
     * @param limb the target id of the limb, or {@code null} for the one of the modifier
     */
    protected final float value(ModifierEnv env, String limb, ValueFloat param)
    {
        float value = this.keyedFloat(env, param.getId(), param.get());

        return limb == null ? value : ModifierTargetOverrides.applyLimb(env.maps(), this.instanceId.get(), limb, param.getId(), value);
    }

    /** The same for one that is never under 0. */
    protected final float positive(ModifierEnv env, String limb, ValueFloat param)
    {
        return Math.max(0F, this.value(env, limb, param));
    }

    /** The same for one that goes from 0 to 1. */
    protected final float part(ModifierEnv env, String limb, ValueFloat param)
    {
        return Math.min(1F, this.positive(env, limb, param));
    }

    /** Reads a tolerance from the parameters it is stored in: the shared one, or another a type has. */
    protected final MotionTolerance tolerance(ModifierEnv env, ValueString by, ValueFloat minSpeed, ValueFloat speedFade, ValueFloat minTurn, ValueFloat turnFade)
    {
        return new MotionTolerance(
            MotionTolerance.By.fromId(by.get()),
            this.value(env, null, minSpeed),
            this.value(env, null, speedFade),
            this.value(env, null, minTurn),
            this.value(env, null, turnFade)
        );
    }
}
