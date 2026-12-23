package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobMotion;
import mchorse.bbs_mod.forms.renderers.mob.MobStepGroup;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.effects.TimeTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierTimeline;
import mchorse.bbs_mod.modifiers.runtime.ProceduralSplit;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The hold of Step Interpolation for a form drawn on a live entity (a transformed player, an entity with a form): there is no
 * channel to read again, so the drawn position and angles are kept and refreshed only when the stepped time of that channel
 * changes. It changes only what is drawn: the position by an offset of the matrix and the angles by swapping the fields of the
 * entity for the duration of the draw (restored by {@link Frame#restore()}); the camera, the hitbox and the real entity are
 * untouched. The local player in first person is never held. The state lives on the form renderer, as the Trail does.
 */
public final class StepLiveHold
{
    private static final int X = 0;
    private static final int Y = 1;
    private static final int Z = 2;
    private static final int YAW = 3;
    private static final int PITCH = 4;
    private static final int HEAD_YAW = 5;
    private static final int BODY_YAW = 6;
    private static final String[] CHANNELS = {"x", "y", "z", "yaw", "pitch", "headYaw", "bodyYaw"};

    private StepLiveHold()
    {}

    /** The held values of one renderer. */
    public static final class State
    {
        private final boolean[] valid = new boolean[CHANNELS.length];
        private final float[] time = new float[CHANNELS.length];
        private final double[] value = new double[CHANNELS.length];
        /* The animation that follows the movement (the age and the limb swing of a mob form): held while a position channel is */
        private boolean motionValid;
        /* The real partial tick of the frame the held values were refreshed for (the clock the physics ask for) */
        private float realPartial;
        private float motionTime;
        private float limbPos;
        private float limbSpeed;
        private float limbPrevSpeed;
        /* The swing the entity had when the step of a group of bones of a mob began, by the stepped time of the group */
        private final Map<Float, float[]> groupLimbs = new HashMap<>();

        public void reset()
        {
            Arrays.fill(this.valid, false);
            this.motionValid = false;
            this.groupLimbs.clear();
        }
    }

    /** What a draw has to put back, and the offset of the position to draw at. */
    public static final class Frame
    {
        public final double dx;
        public final double dy;
        public final double dz;
        /** The partial tick the form is drawn with: the real one, or the held one while the movement is held. */
        public final float partial;

        private final LivingEntity living;
        private final boolean motion;
        private final int age;
        private final float limbPos;
        private final float limbSpeed;
        private final float limbPrevSpeed;
        private final boolean angles;
        private final int textureOffset;
        private final float yaw;
        private final float prevYaw;
        private final float pitch;
        private final float prevPitch;
        private final float headYaw;
        private final float prevHeadYaw;
        private final float bodyYaw;
        private final float prevBodyYaw;

        private Frame(double dx, double dy, double dz, float partial, LivingEntity living, boolean angles, boolean motion)
        {
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
            this.partial = partial;
            this.living = living;
            this.angles = angles;
            this.motion = motion;
            this.age = living.age;
            this.textureOffset = BBSModClient.getTextures().getTickOffset();
            this.limbPos = living.limbAnimator instanceof LimbAnimatorAccessor a ? a.getPos() : 0F;
            this.limbSpeed = living.limbAnimator instanceof LimbAnimatorAccessor a ? a.getSpeed() : 0F;
            this.limbPrevSpeed = living.limbAnimator instanceof LimbAnimatorAccessor a ? a.getPrevSpeed() : 0F;
            this.yaw = living.getYaw();
            this.prevYaw = living.prevYaw;
            this.pitch = living.getPitch();
            this.prevPitch = living.prevPitch;
            this.headYaw = living.headYaw;
            this.prevHeadYaw = living.prevHeadYaw;
            this.bodyYaw = living.bodyYaw;
            this.prevBodyYaw = living.prevBodyYaw;
        }

        /** Puts the angles of the entity back. Always call it, in a {@code finally}. */
        public void restore()
        {
            BBSModClient.getTextures().setTickOffset(this.textureOffset);

            if (this.motion)
            {
                StepAgeShift.clear(this.living);
                this.living.age = this.age;

                if (this.living.limbAnimator instanceof LimbAnimatorAccessor accessor)
                {
                    accessor.setPos(this.limbPos);
                    accessor.setSpeed(this.limbSpeed);
                    accessor.setPrevSpeed(this.limbPrevSpeed);
                }
            }

            if (!this.angles)
            {
                return;
            }

            this.living.setYaw(this.yaw);
            this.living.prevYaw = this.prevYaw;
            this.living.setPitch(this.pitch);
            this.living.prevPitch = this.prevPitch;
            this.living.headYaw = this.headYaw;
            this.living.prevHeadYaw = this.prevHeadYaw;
            this.living.bodyYaw = this.bodyYaw;
            this.living.prevBodyYaw = this.prevBodyYaw;
        }
    }

    /**
     * What the Step modifiers of the form cover on this frame, with the held values refreshed (nothing is changed on the entity
     * yet: {@link Plan#begin()} does that for the draw). The Trail reads it to follow the held movement. {@code null} when
     * nothing is held (no Step, first person...).
     */
    public static Plan plan(Form form, LivingEntity living, float partial)
    {
        if (form == null || living == null || !ModifiersFeatures.isEnabled())
        {
            return null;
        }

        FormRenderer<?> renderer = FormUtilsClient.getRenderer(form);

        if (renderer == null)
        {
            return null;
        }

        State state = renderer.stepLive;
        MinecraftClient client = MinecraftClient.getInstance();

        ModifierTimeline timeline = ModifierTimeline.of(form.modifiers, null, ModifierKeyframeContext.FORM_DEFAULTS, null);

        if (timeline.isEmpty() || (living == client.player && client.options.getPerspective().isFirstPerson()))
        {
            state.reset();

            return null;
        }

        float clock = living.age + partial;
        double[] drawn = drawn(living, partial);
        double[] offset = new double[3];
        boolean angles = false;
        double[] held = new double[CHANNELS.length];
        boolean[] covered = new boolean[CHANNELS.length];

        for (int i = 0; i < CHANNELS.length; i++)
        {
            TimeTarget channel = TimeTarget.channel(CHANNELS[i]);

            covered[i] = timeline.covers(channel, clock);

            if (!covered[i])
            {
                state.valid[i] = false;

                continue;
            }

            float stepped = timeline.timeOf(channel, clock);

            if (!state.valid[i] || state.time[i] != stepped)
            {
                state.value[i] = drawn[i];
                state.time[i] = stepped;
                state.valid[i] = true;
            }

            held[i] = state.value[i];
        }

        for (int i = X; i <= Z; i++)
        {
            offset[i] = covered[i] ? held[i] - drawn[i] : 0D;
        }

        for (int i = YAW; i <= BODY_YAW; i++)
        {
            angles |= covered[i];
        }

        /* The procedural animation of the form (the age, the limb swing and the partial tick the animators read) belongs to the Pose
         * group: it is held at the stepped time of the pose, apart from the position and the angles of the Movement group */
        boolean motion = timeline.covers(TimeTarget.PROCEDURAL, clock);
        float poseTime = timeline.timeOf(TimeTarget.PROCEDURAL, clock);
        float partialHeld = partial;

        state.realPartial = partial;

        if (motion)
        {
            float time = poseTime;

            if (!state.motionValid || state.motionTime != time)
            {
                state.motionTime = time;
                state.motionValid = true;

                if (living.limbAnimator instanceof LimbAnimatorAccessor accessor)
                {
                    state.limbPos = accessor.getPos();
                    state.limbSpeed = accessor.getSpeed();
                    state.limbPrevSpeed = accessor.getPrevSpeed();
                }
            }

            partialHeld = time - (float) Math.floor(time);
        }
        else
        {
            state.motionValid = false;
        }

        /* The channel whose stepped time the copies of a Trail sample the past at */
        String timeChannel = null;

        for (int i : new int[] {X, Z, Y, BODY_YAW, YAW, HEAD_YAW, PITCH})
        {
            if (covered[i])
            {
                timeChannel = CHANNELS[i];

                break;
            }
        }

        /* The frame of the animated textures follows the stepped time: the clock of the textures is shifted by the lag */
        int textureShift = (int) (Math.floor(timeline.timeOf(TimeTarget.TEXTURES, clock)) - Math.floor(clock));

        return new Plan(living, state, timeline, covered, held, offset, angles, motion, motion ? poseTime : 0F, partialHeld, timeChannel, textureShift, groupsOf(form, timeline, state, living, clock));
    }

    /**
     * The bones of a mob form that the Limb scope of a Step shows at a time of their own, with the values of the entity at that time. They are
     * read here, before the entity is held at the time of the rest of the mob: the age is the floor of the time, the swing the one the entity had
     * when that step began (kept until the time changes), or the live one when the group is not stepped now.
     */
    private static List<MobStepGroup> groupsOf(Form form, ModifierTimeline timeline, State state, LivingEntity living, float clock)
    {
        if (!(form instanceof MobForm))
        {
            state.groupLimbs.clear();

            return List.of();
        }

        ProceduralSplit split = ProceduralSplit.of(timeline, FormUtilsClient.getBones(form), clock);

        if (split.isUniform())
        {
            state.groupLimbs.clear();

            return List.of();
        }

        List<MobStepGroup> groups = new ArrayList<>();

        state.groupLimbs.keySet().retainAll(split.bones().keySet());

        for (Map.Entry<Float, Set<String>> entry : split.bones().entrySet())
        {
            float at = entry.getKey();
            float whole = (float) Math.floor(at);
            float[] limbs = {0F, 0F, 0F};

            if (living.limbAnimator instanceof LimbAnimatorAccessor accessor)
            {
                limbs = at == clock ? new float[] {accessor.getPos(), accessor.getSpeed(), accessor.getPrevSpeed()}
                    : state.groupLimbs.computeIfAbsent(at, (key) -> new float[] {accessor.getPos(), accessor.getSpeed(), accessor.getPrevSpeed()});
            }

            groups.add(new MobStepGroup(entry.getValue(), new MobMotion((int) whole, limbs[0], limbs[1], limbs[2], at - whole)));
        }

        return groups;
    }

    /** What a frame holds: the values, the offset, and the time the past is read at. */
    public static final class Plan
    {
        private final LivingEntity living;
        private final State state;
        private final ModifierTimeline timeline;
        private final boolean[] covered;
        private final double[] held;
        private final double[] offset;
        private final boolean angles;
        private final boolean motion;
        private final float leadTime;
        private final float partial;
        private final String timeChannel;
        private final int textureShift;
        private final List<MobStepGroup> groups;

        private Plan(LivingEntity living, State state, ModifierTimeline timeline, boolean[] covered, double[] held, double[] offset, boolean angles, boolean motion, float leadTime, float partial, String timeChannel, int textureShift, List<MobStepGroup> groups)
        {
            this.groups = groups;
            this.living = living;
            this.state = state;
            this.timeline = timeline;
            this.covered = covered;
            this.held = held;
            this.offset = offset;
            this.angles = angles;
            this.motion = motion;
            this.leadTime = leadTime;
            this.partial = partial;
            this.timeChannel = timeChannel;
            this.textureShift = textureShift;
        }

        /** @return the bones of a mob that a Step shows at a time of their own, with their values; empty for any other form */
        public List<MobStepGroup> stepGroups()
        {
            return this.groups;
        }

        /** The procedural time of the whole form and the bones that show another one, for the copies of a Trail (read at the time the Trail asks for the pose). */
        public ProceduralSplit split(Collection<String> bones, float time)
        {
            return ProceduralSplit.of(this.timeline, bones, time);
        }

        /** The position of the form on an axis: the held one when a Step holds it, the given drawn one otherwise. */
        public double position(int axis, double drawn)
        {
            return this.covered[axis] ? this.held[axis] : drawn;
        }

        public double x(double drawn)
        {
            return this.position(X, drawn);
        }

        public double y(double drawn)
        {
            return this.position(Y, drawn);
        }

        public double z(double drawn)
        {
            return this.position(Z, drawn);
        }

        public double bodyYaw(double drawn)
        {
            return this.position(BODY_YAW, drawn);
        }

        /**
         * The time a copy of a Trail reads its past at: the one the body showed at that time, so the copies step with the body.
         * The Trail counts its time one tick behind the clock of the entity ({@code age - 1 + partial}).
         */
        public float time(float trailTime, Modifier trail)
        {
            if (this.timeChannel == null)
            {
                /* No movement held: the body shows a stepped pose (its procedural animation), if any */
                return this.motion
                    ? this.timeline.timeOf(TimeTarget.PROCEDURAL, trailTime + 1F, trail) - 1F
                    : trailTime;
            }

            return this.timeline.timeOf(TimeTarget.channel(this.timeChannel), trailTime + 1F, trail) - 1F;
        }

        /**
         * How much later than {@link #time} the positions of the copies are read. When the movement is not held (its group is off)
         * the time of the copies is the stepped one of the pose, but where they are has to follow the real movement smoothly.
         */
        public float positionShift(float trailTime, Modifier trail)
        {
            return this.timeChannel == null ? trailTime - this.time(trailTime, trail) : 0F;
        }

        /**
         * How much later than {@link #time} the baked poses of the copies are read: the time of the copies follows the movement when
         * it is held, but a pose that is not stepped (Pose off) has to be read at the real time, and one that is, at its own step.
         */
        public float poseShift(float trailTime, Modifier trail)
        {
            /* All the Steps of the stack (also the ones after the Trail, which step what it draws), as the film reads the pose of the copies */
            float pose = this.motion
                ? this.timeline.timeOf(TimeTarget.PROCEDURAL, trailTime + 1F) - 1F
                : trailTime;

            return pose - this.time(trailTime, trail);
        }

        /** How far behind the clock the stepped time can be (what a history of the past has to cover in addition). */
        public float lag(float clock, Modifier trail)
        {
            return this.timeline.lagOf(TimeTarget.ANY, clock, trail);
        }

        /** Puts the held values on the entity for the draw; call {@link Frame#restore()} in a {@code finally}. */
        public Frame begin()
        {
            Frame frame = new Frame(this.offset[X], this.offset[Y], this.offset[Z], this.partial, this.living, this.angles, this.motion);
            LivingEntity living = this.living;

            if (this.textureShift != 0)
            {
                BBSModClient.getTextures().setTickOffset(this.textureShift);
            }

            if (this.motion)
            {
                StepAgeShift.set(living, (living.age + this.state.realPartial) - this.leadTime);
                living.age = (int) Math.floor(this.leadTime);

                if (living.limbAnimator instanceof LimbAnimatorAccessor accessor)
                {
                    accessor.setPos(this.state.limbPos);
                    accessor.setSpeed(this.state.limbSpeed);
                    accessor.setPrevSpeed(this.state.limbPrevSpeed);
                }
            }

            if (this.covered[YAW])
            {
                living.setYaw((float) this.held[YAW]);
                living.prevYaw = (float) this.held[YAW];
            }

            if (this.covered[PITCH])
            {
                living.setPitch((float) this.held[PITCH]);
                living.prevPitch = (float) this.held[PITCH];
            }

            if (this.covered[HEAD_YAW])
            {
                living.headYaw = (float) this.held[HEAD_YAW];
                living.prevHeadYaw = (float) this.held[HEAD_YAW];
            }

            if (this.covered[BODY_YAW])
            {
                living.bodyYaw = (float) this.held[BODY_YAW];
                living.prevBodyYaw = (float) this.held[BODY_YAW];
            }

            return frame;
        }
    }

    /** The values the entity is drawn with now: the lerp of the previous and the current ones. */
    private static double[] drawn(LivingEntity living, float partial)
    {
        double[] values = new double[CHANNELS.length];

        values[X] = MathHelper.lerp(partial, living.prevX, living.getX());
        values[Y] = MathHelper.lerp(partial, living.prevY, living.getY());
        values[Z] = MathHelper.lerp(partial, living.prevZ, living.getZ());
        values[YAW] = MathHelper.lerpAngleDegrees(partial, living.prevYaw, living.getYaw());
        values[PITCH] = MathHelper.lerp(partial, living.prevPitch, living.getPitch());
        values[HEAD_YAW] = MathHelper.lerpAngleDegrees(partial, living.prevHeadYaw, living.headYaw);
        values[BODY_YAW] = MathHelper.lerpAngleDegrees(partial, living.prevBodyYaw, living.bodyYaw);

        return values;
    }
}
