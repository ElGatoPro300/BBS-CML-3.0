package mchorse.bbs_mod.camera.clips.modifiers;

import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.List;

/**
 * Look modifier
 * 
 * This modifier locks fixture's angle so it would always look in the 
 * direction of entity. Relative yaw and pitch is also supported.
 */
public class LookClip extends EntityClip
{
    /** Squared distance (in blocks) under which the camera is considered to be standing still. */
    private static final double STILL = 1E-9D;

    public final ValueBoolean relative = new ValueBoolean("relative");
    public final ValueBoolean atBlock = new ValueBoolean("atBlock");
    public final ValueBoolean forward = new ValueBoolean("forward");
    public final ValuePoint block = new ValuePoint("block", new Point(0, 0, 0));

    private final Position sample = new Position();

    public LookClip()
    {
        super();

        this.add(this.relative);
        this.add(this.atBlock);
        this.add(this.forward);
        this.add(this.block);
    }

    @Override
    public void applyClip(ClipContext context, Position position)
    {
        List<IEntity> entities = this.getEntities(context);

        boolean atBlock = this.atBlock.get();
        boolean forward = this.forward.get();

        if (entities.isEmpty() && !(atBlock || forward))
        {
            return;
        }

        if (forward)
        {
            this.lookForward(context, position);

            return;
        }

        /* Relative turns by as much as the clips underneath turned since the start of this clip */
        if (!this.relative.get() || !context.applyUnderneath(this.tick.get(), 0F, this.position))
        {
            this.position.copy(position);
        }

        double x = 0;
        double y = 0;
        double z = 0;

        if (atBlock)
        {
            Point block = this.block.get();

            x = block.x;
            y = block.y;
            z = block.z;
        }
        else
        {
            double size = entities.size();

            for (IEntity entity : entities)
            {
                x += Lerps.lerp(entity.getPrevX(), entity.getX(), context.transition) / size;
                y += Lerps.lerp(entity.getPrevY(), entity.getY(), context.transition) / size;
                z += Lerps.lerp(entity.getPrevZ(), entity.getZ(), context.transition) / size;
            }
        }

        Point point = this.offset.get();

        x += point.x;
        y += point.y;
        z += point.z;

        double dX = x - position.point.x;
        double dY = y - position.point.y;
        double dZ = z - position.point.z;

        Angle angle = Angle.angle(dX, dY, dZ);

        float yaw = angle.yaw;
        float pitch = angle.pitch;

        if (this.relative.get())
        {
            yaw += position.angle.yaw - this.position.angle.yaw;
            pitch += position.angle.pitch - this.position.angle.pitch;
        }

        position.angle.set(yaw, pitch);
    }

    /**
     * Look where the camera goes. While it stands still, it keeps the direction of its last movement within
     * this clip, or takes the one of its next movement when it didn't move yet. A camera that never moves keeps
     * the angle of the clips underneath.
     */
    private void lookForward(ClipContext context, Position position)
    {
        int start = this.tick.get();
        double now = context.ticks + (double) context.transition;
        double before = Math.max(start, now - 1D);

        if (this.moved(context, before, position))
        {
            this.face(position, this.sample, position);

            return;
        }

        int tick = this.findMovement(context, position, context.ticks, start, -1);

        if (tick >= 0)
        {
            this.moved(context, tick, position);
            this.face(position, this.sample, position);

            return;
        }

        tick = this.findMovement(context, position, context.ticks, start + this.duration.get() - 1, 1);

        if (tick >= 0)
        {
            this.moved(context, tick, position);
            this.face(position, position, this.sample);
        }
    }

    /**
     * Find the tick closest to {@code from}, towards {@code limit}, where the camera is somewhere else. It searches
     * by doubling the step and then by halves, so a long stop doesn't cost an evaluation per tick.
     *
     * @return -1 when the camera is at the same place all the way to the limit
     */
    private int findMovement(ClipContext context, Position position, int from, int limit, int direction)
    {
        int length = (limit - from) * direction;
        int still = 0;
        int step = 1;

        while (still < length)
        {
            int reach = Math.min(step, length);

            if (this.moved(context, from + reach * direction, position))
            {
                while (reach - still > 1)
                {
                    int middle = (still + reach) / 2;

                    if (this.moved(context, from + middle * direction, position))
                    {
                        reach = middle;
                    }
                    else
                    {
                        still = middle;
                    }
                }

                return from + reach * direction;
            }

            still = reach;
            step *= 2;
        }

        return -1;
    }

    /** Sample the clips underneath into {@link #sample}, and tell whether the camera is elsewhere at that time. */
    private boolean moved(ClipContext context, double time, Position position)
    {
        int tick = (int) Math.floor(time);

        if (!context.applyUnderneath(tick, (float) (time - tick), this.sample))
        {
            return false;
        }

        double dX = position.point.x - this.sample.point.x;
        double dY = position.point.y - this.sample.point.y;
        double dZ = position.point.z - this.sample.point.z;

        return dX * dX + dY * dY + dZ * dZ > STILL;
    }

    private void face(Position position, Position from, Position to)
    {
        Angle angle = Angle.angle(from.point, to.point);

        position.angle.set(angle.yaw, angle.pitch);
    }

    @Override
    public Clip create()
    {
        return new LookClip();
    }
}
