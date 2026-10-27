package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.mixin.LimbAnimatorAccessor;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.runtime.ModifierEvaluationOrder;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

import java.util.Arrays;
import java.util.List;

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
        private float motionTime;
        private float limbPos;
        private float limbSpeed;
        private float limbPrevSpeed;

        public void reset()
        {
            Arrays.fill(this.valid, false);
            this.motionValid = false;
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
            if (this.motion)
            {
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
     * Holds what the Step modifiers of the form cover on this frame: the position is returned as an offset, the angles are set on
     * the entity until {@link Frame#restore()}. {@code null} when nothing is held (no Step, first person...).
     */
    public static Frame apply(Form form, LivingEntity living, float partial)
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

        if (!StepTimeline.hasStep(form.modifiers.getAllTyped()) || (living == client.player && client.options.getPerspective().isFirstPerson()))
        {
            state.reset();

            return null;
        }

        List<Modifier> stack = ModifierEvaluationOrder.merge(form.modifiers, null);
        float clock = living.age + partial;
        double[] drawn = drawn(living, partial);
        double[] offset = new double[3];
        boolean angles = false;
        Frame frame = null;
        double[] held = new double[CHANNELS.length];
        boolean[] covered = new boolean[CHANNELS.length];

        for (int i = 0; i < CHANNELS.length; i++)
        {
            covered[i] = StepTimeline.channelCovered(stack, ModifierKeyframeContext.FORM_DEFAULTS, null, CHANNELS[i], clock);

            if (!covered[i])
            {
                state.valid[i] = false;

                continue;
            }

            float stepped = StepTimeline.channelTime(stack, null, ModifierKeyframeContext.FORM_DEFAULTS, null, CHANNELS[i], clock);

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

        /* What animates with the movement: the age and the limb swing, held at the stepped time of the first position channel held */
        int lead = covered[X] ? X : (covered[Z] ? Z : (covered[Y] ? Y : -1));
        boolean motion = lead >= 0;
        float partialHeld = partial;

        if (motion)
        {
            float time = state.time[lead];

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

        frame = new Frame(offset[X], offset[Y], offset[Z], partialHeld, living, angles, motion);

        if (motion)
        {
            living.age = (int) Math.floor(state.time[lead]);

            if (living.limbAnimator instanceof LimbAnimatorAccessor accessor)
            {
                accessor.setPos(state.limbPos);
                accessor.setSpeed(state.limbSpeed);
                accessor.setPrevSpeed(state.limbPrevSpeed);
            }
        }

        if (covered[YAW])
        {
            living.setYaw((float) held[YAW]);
            living.prevYaw = (float) held[YAW];
        }

        if (covered[PITCH])
        {
            living.setPitch((float) held[PITCH]);
            living.prevPitch = (float) held[PITCH];
        }

        if (covered[HEAD_YAW])
        {
            living.headYaw = (float) held[HEAD_YAW];
            living.prevHeadYaw = (float) held[HEAD_YAW];
        }

        if (covered[BODY_YAW])
        {
            living.bodyYaw = (float) held[BODY_YAW];
            living.prevBodyYaw = (float) held[BODY_YAW];
        }

        return frame;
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
