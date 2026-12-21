package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;

import org.joml.Matrix4d;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Map;

/**
 * Where a point of the world stands in the space of the replay a mask volume follows, for the CPU masks of the particles. The
 * transform of each volume is worked out once for each draw ({@link #clear()} starts one).
 */
public final class ColorReplayPoints
{
    private static final Matrix4d NO_REPLAY = new Matrix4d();

    /** The world-to-replay transform of each volume that follows a replay, for the draw that is running; {@link #NO_REPLAY} when it has none. */
    private final Map<ColorMaskVolume, Matrix4d> replays = new HashMap<>();
    private final Vector3d point = new Vector3d();

    public void clear()
    {
        this.replays.clear();
    }

    /** The point of the world in the space of the replay the volume follows; {@code false} when it cannot be reached. */
    public boolean toReplay(ColorMaskVolume volume, double x, double y, double z, double[] out)
    {
        Matrix4d toWorld = this.replays.get(volume);

        if (toWorld == null)
        {
            Matrix4d origin = ColorReplayView.replayToWorld(volume.replayFrom(), volume.replay(), volume.replayMix(), volume.replayRotation());

            toWorld = origin == null || Math.abs(origin.determinant()) <= 1E-12D ? NO_REPLAY : origin.invert();
            this.replays.put(volume, toWorld);
        }

        if (toWorld == NO_REPLAY)
        {
            return false;
        }

        toWorld.transformPosition(x, y, z, this.point);
        out[0] = this.point.x;
        out[1] = this.point.y;
        out[2] = this.point.z;

        return true;
    }
}
