package mchorse.bbs_mod.modifiers.spring;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.geometry.GeometryTarget;
import mchorse.bbs_mod.modifiers.geometry.IGeometryModifier;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.motion.FollowsMotion;
import mchorse.bbs_mod.modifiers.motion.MotionFrame;
import mchorse.bbs_mod.modifiers.motion.MotionSettings;
import mchorse.bbs_mod.modifiers.motion.MotionTolerance;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import org.joml.Vector3f;

/** The form, or some of its limbs, goes after where it is posed as if it hung from a spring: late, and past it before it stops. */
public class SpringModifier extends Modifier implements IGeometryModifier, FollowsMotion
{
    public static final Link ID = Link.bbs("spring");

    private static final MotionTolerance ANY = new MotionTolerance(MotionTolerance.By.SPEED, 0F, 0F, 0F, 0F);

    /** Swings per second. */
    public final ValueFloat speed = new ValueFloat("speed", 3F, SpringCurve.MIN_SPEED, SpringCurve.MAX_SPEED);
    public final ValueFloat bounce = new ValueFloat("bounce", 0.5F, 0F, SpringCurve.MAX_BOUNCE);
    /** How much of the place goes after it, on each axis of the form. */
    public final ValueFloat positionX = new ValueFloat("position_x", 1F, -10F, 10F);
    public final ValueFloat positionY = new ValueFloat("position_y", 1F, -10F, 10F);
    public final ValueFloat positionZ = new ValueFloat("position_z", 1F, -10F, 10F);
    public final ValueFloat turn = new ValueFloat("turn", 1F, -10F, 10F);
    public final ValueFloat size = new ValueFloat("size", 1F, -10F, 10F);
    /** Blocks; 0 is no limit. */
    public final ValueFloat maxDistance = new ValueFloat("max_distance", 1F, 0F, 1000F);
    /** Only with each bone by itself: how much slower each one is than the one before. */
    public final ValueFloat chainDelay = new ValueFloat("chain_delay", 0.25F, 0F, 2F);
    /** Which motion counts ({@link MotionFrame}). Stored, not keyed. */
    public final ValueString motion = new ValueString("motion", MotionFrame.WORLD.id);
    /** A step longer than this (blocks in a tick) is a teleport or a cut; 0 is off. Stored, not keyed. */
    public final ValueFloat cutDistance = new ValueFloat("cut_distance", 8F, 0F, 100000F);
    /** Limb scope: the limb stays on its joint and swings, instead of coming off it. Stored, not keyed. */
    public final ValueBoolean keepJoints = new ValueBoolean("keep_joints", true);
    /** Limb scope: each bone goes by itself, not as one piece with the limb it hangs from. Stored, not keyed. */
    public final ValueBoolean separateBones = new ValueBoolean("separate_bones", false);

    public SpringModifier()
    {
        this.add(this.speed);
        this.add(this.bounce);
        this.add(this.positionX);
        this.add(this.positionY);
        this.add(this.positionZ);
        this.add(this.turn);
        this.add(this.size);
        this.add(this.maxDistance);
        this.add(this.chainDelay);
        this.add(this.motion);
        this.add(this.cutDistance);
        this.add(this.keepJoints);
        this.add(this.separateBones);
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
        PieceReach reach = strength <= 0F ? PieceReach.whole(0F) : this.reach(PieceReach.of(this, env, target.prefix(), false), !target.prefix().isEmpty());

        if (!reach.isNone())
        {
            target.table().contribute(this.instanceId.get(), this.effect(env, strength), reach);
        }
    }

    /** The body parts that are included go along with the form: each one after its own place, they would come off it. */
    private PieceReach reach(PieceReach reach, boolean bodyPart)
    {
        if (reach.form() <= 0F || !this.targetFilter.includeBodyParts.get())
        {
            return reach;
        }

        return new PieceReach(0F, bodyPart ? reach.self() : Math.max(reach.self(), reach.form()), reach.limbs(), false);
    }

    private SpringEffect effect(ModifierEnv env, float strength)
    {
        float speed = this.keyedFloat(env, "speed", this.speed.get());
        float bounce = this.keyedFloat(env, "bounce", this.bounce.get());
        float chainDelay = this.separateBones.get() ? Math.max(0F, this.keyedFloat(env, "chain_delay", this.chainDelay.get())) : 0F;
        double window = SpringCurve.of(speed / (1F + chainDelay * SpringEffect.MAX_DEPTH), bounce).window();

        return new SpringEffect(
            new MotionSettings((float) window, MotionFrame.fromId(this.motion.get()), this.cutDistance.get(), ANY, null, false),
            speed,
            bounce,
            new Vector3f(
                this.keyedFloat(env, "position_x", this.positionX.get()),
                this.keyedFloat(env, "position_y", this.positionY.get()),
                this.keyedFloat(env, "position_z", this.positionZ.get())
            ),
            this.keyedFloat(env, "turn", this.turn.get()),
            this.keyedFloat(env, "size", this.size.get()),
            Math.max(0F, this.keyedFloat(env, "max_distance", this.maxDistance.get())),
            this.keepJoints.get(),
            this.separateBones.get(),
            chainDelay,
            strength,
            false
        );
    }
}
