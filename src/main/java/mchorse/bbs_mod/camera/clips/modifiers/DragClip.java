package mchorse.bbs_mod.camera.clips.modifiers;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.interps.Lerps;

/**
 * Drag modifier
 * 
 * This modifier is responsible for creating follow like 
 * behavior by memorizing previous position/angle and then 
 * linearly interpolating it using given factor.
 */
public class DragClip extends ComponentClip
{
    /** The share of an old position that can no longer be noticed. */
    private static final double FORGOTTEN = 1E-5D;

    public final ValueBoolean deterministic = new ValueBoolean("deterministic", true);
    public final ValueFloat factor = new ValueFloat("factor", 0.5F, 0F, 1F);
    public final ValueInt rate = new ValueInt("rate", 60, 1, 300);

    private Position original = new Position();
    private Position current = new Position();

    private boolean cached;
    private double prevX;
    private double prevY;
    private double prevZ;
    private float prevYaw;
    private float prevPitch;
    private float prevRoll;
    private float prevFov;

    public DragClip()
    {
        super();

        this.add(this.deterministic);
        this.add(this.factor);
        this.add(this.rate);
    }

    public void resetCache()
    {
        this.cached = false;
    }

    @Override
    public void applyClip(ClipContext context, Position position)
    {
        if (this.active.get() == 0)
        {
            return;
        }

        if (!this.cached)
        {
            this.cached = true;
            this.prevX = position.point.x;
            this.prevY = position.point.y;
            this.prevZ = position.point.z;
            this.prevYaw = position.angle.yaw;
            this.prevPitch = position.angle.pitch;
            this.prevRoll = position.angle.roll;
            this.prevFov = position.angle.fov;
        }

        float factor = this.factor.get();

        if (this.deterministic.get())
        {
            this.applyDeterministic(context, position, factor);

            return;
        }

        context.applyUnderneath(context.ticks, context.transition, this.current);

        if (this.isActive(0)) position.point.x = this.prevX = Lerps.lerp(this.prevX, this.current.point.x, factor);
        if (this.isActive(1)) position.point.y = this.prevY = Lerps.lerp(this.prevY, this.current.point.y, factor);
        if (this.isActive(2)) position.point.z = this.prevZ = Lerps.lerp(this.prevZ, this.current.point.z, factor);
        if (this.isActive(3)) position.angle.yaw = this.prevYaw = (float) Lerps.lerpYaw(this.prevYaw, this.current.angle.yaw, factor);
        if (this.isActive(4)) position.angle.pitch = this.prevPitch = Lerps.lerp(this.prevPitch, this.current.angle.pitch, factor);
        if (this.isActive(5)) position.angle.roll = this.prevRoll = Lerps.lerp(this.prevRoll, this.current.angle.roll, factor);
        if (this.isActive(6)) position.angle.fov = this.prevFov = Lerps.lerp(this.prevFov, this.current.angle.fov, factor);
    }

    /**
     * Follow the clips underneath from the past up to now, at {@link #rate} steps per second. Every step forgets a
     * part of the ones before, so only the steps that can still be noticed are evaluated.
     */
    private void applyDeterministic(ClipContext context, Position position, float factor)
    {
        int offset = this.tick.get();
        float rate = this.rate.get() / 20F;
        float steps = (context.relativeTick + context.transition) * rate;
        int last = (int) steps;
        int first = Math.max(0, last - this.getMemory(factor));
        float start = first / rate;

        this.original.copy(position);

        if (!context.applyUnderneathAt(offset + (int) start, start % 1F, this.current) && first > 0)
        {
            /* Nothing plays there: what it held comes from the clips before */
            first = 0;
            context.applyUnderneathAt(offset, 0F, this.current);
        }

        position.copy(this.current);

        if (factor > 0F)
        {
            for (int i = first + 1; i <= last; i++)
            {
                float tick = i / rate;

                context.applyUnderneathAt(offset + (int) tick, tick % 1F, this.current);
                this.follow(position, factor);
            }

            /* The part of a step since the last whole one, or the camera would move at the rate and not at the FPS */
            float rest = steps - last;

            if (rest > 0.0001F)
            {
                context.applyUnderneathAt(context.ticks, context.transition, this.current);
                this.follow(position, 1F - (float) Math.pow(1F - factor, rest));
            }
        }

        if (!this.isActive(0)) position.point.x = this.original.point.x;
        if (!this.isActive(1)) position.point.y = this.original.point.y;
        if (!this.isActive(2)) position.point.z = this.original.point.z;
        if (!this.isActive(3)) position.angle.yaw = this.original.angle.yaw;
        if (!this.isActive(4)) position.angle.pitch = this.original.angle.pitch;
        if (!this.isActive(5)) position.angle.roll = this.original.angle.roll;
        if (!this.isActive(6)) position.angle.fov = this.original.angle.fov;
    }

    /** After how many steps what is left of a position is less than {@link #FORGOTTEN}. */
    private int getMemory(float factor)
    {
        if (factor <= 0F)
        {
            return Integer.MAX_VALUE;
        }

        return factor >= 1F ? 1 : (int) Math.ceil(Math.log(FORGOTTEN) / Math.log(1D - factor));
    }

    /** Bring the position closer to the current one of the clips underneath. */
    private void follow(Position position, float factor)
    {
        position.point.x = Lerps.lerp(position.point.x, this.current.point.x, factor);
        position.point.y = Lerps.lerp(position.point.y, this.current.point.y, factor);
        position.point.z = Lerps.lerp(position.point.z, this.current.point.z, factor);
        position.angle.yaw = (float) Lerps.lerpYaw(position.angle.yaw, this.current.angle.yaw, factor);
        position.angle.pitch = Lerps.lerp(position.angle.pitch, this.current.angle.pitch, factor);
        position.angle.roll = Lerps.lerp(position.angle.roll, this.current.angle.roll, factor);
        position.angle.fov = Lerps.lerp(position.angle.fov, this.current.angle.fov, factor);
    }

    @Override
    public Clip create()
    {
        return new DragClip();
    }
}
