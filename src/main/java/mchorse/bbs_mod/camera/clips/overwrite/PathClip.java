package mchorse.bbs_mod.camera.clips.overwrite;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.values.ValuePositions;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.interps.Lerps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Path camera fixture
 *
 * This fixture is responsible for making smooth camera movements.
 */
public class PathClip extends CameraClip
{
    /**
     * List of points in this fixture
     */
    public final ValuePositions points = new ValuePositions("points");

    public final Interpolation interpolationPoint = new Interpolation("interpPoint", Interpolations.MAP, BBSSettings.getDefaultPathInterpolation());
    public final Interpolation interpolationAngle = new Interpolation("interpAngle", Interpolations.MAP, BBSSettings.getDefaultPathInterpolation());

    /** Whether yaw and roll turn the short way between the points. Off for the films saved before it existed. */
    public final ValueBoolean shortestTurn = new ValueBoolean("shortestTurn", false);

    public PathClip()
    {
        super();

        this.add(this.points);
        this.add(this.interpolationPoint);
        this.add(this.interpolationAngle);
        this.add(this.shortestTurn);
    }

    public Position getPoint(int index)
    {
        int size = this.size();

        if (size == 0)
        {
            return new Position(0, 0, 0, 0, 0);
        }

        if (index >= size)
        {
            return this.points.get(size - 1);
        }

        if (index < 0)
        {
            return this.points.get(0);
        }

        return this.points.get(index);
    }

    /**
     * Angle of the point at the index. With {@link #shortestTurn}, yaw and roll are carried from the first
     * point on, so that they never jump a full turn from one pair of points to the next.
     */
    public Angle getPointAngle(int index)
    {
        Angle angle = this.getPoint(index).angle.copy();

        if (!this.shortestTurn.get() || this.size() == 0)
        {
            return angle;
        }

        Angle first = this.getPoint(0).angle;

        angle.yaw = first.yaw;
        angle.roll = first.roll;

        for (int i = 1, c = Math.min(index, this.size() - 1); i <= c; i++)
        {
            Angle next = this.getPoint(i).angle;

            angle.yaw = Lerps.normalizeYaw(angle.yaw, next.yaw);
            angle.roll = Lerps.normalizeYaw(angle.roll, next.roll);
        }

        return angle;
    }

    public int size()
    {
        return this.points.size();
    }

    /**
     * Return the frame for point at the index   
     */
    public int getTickForPoint(int index)
    {
        return (int) ((index / (float) (this.size() - 1)) * this.duration.get());
    }

    @Override
    public void fromCamera(Camera camera)
    {
        this.points.add(new Position(camera));
        this.shortestTurn.set(true);
    }

    @Override
    public void applyClip(ClipContext context, Position position)
    {
        int duration = this.duration.get();

        if (this.points.size() == 0 || duration == 0)
        {
            return;
        }

        int length = this.size() - 1;
        int index;
        float x;

        x = (context.relativeTick + context.transition) / (float) duration;
        x = MathUtils.clamp(x * length, 0, length);
        index = (int) Math.floor(x);
        x = x - index;

        this.applyAngle(position.angle, index, x);
        this.applyPoint(position.point, index, x);
    }

    /**
     * Apply point 
     */
    private void applyPoint(Point point, int index, float progress)
    {
        Position p0 = this.getPoint(index - 1);
        Position p1 = this.getPoint(index);
        Position p2 = this.getPoint(index + 1);
        Position p3 = this.getPoint(index + 2);

        double x = this.interpolationPoint.interpolate(IInterp.context.set(p0.point.x, p1.point.x, p2.point.x, p3.point.x, progress));
        double y = this.interpolationPoint.interpolate(IInterp.context.set(p0.point.y, p1.point.y, p2.point.y, p3.point.y, progress));
        double z = this.interpolationPoint.interpolate(IInterp.context.set(p0.point.z, p1.point.z, p2.point.z, p3.point.z, progress));

        point.set(x, y, z);
    }

    /**
     * Apply angle  
     */
    private void applyAngle(Angle angle, int index, float progress)
    {
        Angle p0 = this.getPointAngle(index - 1);
        Angle p1 = this.getPointAngle(index);
        Angle p2 = this.getPointAngle(index + 1);
        Angle p3 = this.getPointAngle(index + 2);

        /* Interpolating the angle */
        float yaw   = (float) this.interpolationAngle.interpolate(IInterp.context.set(p0.yaw, p1.yaw, p2.yaw, p3.yaw, progress));
        float pitch = (float) this.interpolationAngle.interpolate(IInterp.context.set(p0.pitch, p1.pitch, p2.pitch, p3.pitch, progress));
        float roll  = (float) this.interpolationAngle.interpolate(IInterp.context.set(p0.roll, p1.roll, p2.roll, p3.roll, progress));
        float fov   = (float) this.interpolationAngle.interpolate(IInterp.context.set(p0.fov, p1.fov, p2.fov, p3.fov, progress));

        angle.set(yaw, pitch, roll, fov);
    }

    @Override
    public Clip create()
    {
        return new PathClip();
    }

    @Override
    protected void breakDownClip(Clip original, int offset)
    {
        super.breakDownClip(original, offset);

        if (this.points.size() < 2)
        {
            return;
        }

        PathClip path = (PathClip) original;
        Position position = new Position();

        path.apply(new CameraClipContext().setup(offset, 0), position);

        float factor = (offset / (float) original.duration.get()) * (this.size() - 1);
        int originalPoints = (int) Math.ceil(factor);
        int thisPoints = (int) Math.floor(factor);

        List<Position> oP = new ArrayList<>();
        List<Position> tP = new ArrayList<>();

        for (int i = 0; i < originalPoints; i++)
        {
            oP.add(path.points.get(i).copy());
        }

        oP.add(position.copy());

        for (int i = this.points.size() - 1; i > thisPoints; i--)
        {
            tP.add(this.points.get(i).copy());
        }

        tP.add(position.copy());

        Collections.reverse(tP);

        path.points.set(oP);
        this.points.set(tP);
    }
}
