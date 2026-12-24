package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * The way a piece came from, as one thing. It is the way of its centre. A piece that spins in place hardly moves its centre, so there it is the one of a
 * point fixed to it, and between the two it changes little by little. Zero-UI.
 *
 * @param direction where it goes, in the space of the root of the form, of length 1: straight from where it came
 * @param unit      how many blocks a unit of that space is along the direction
 * @param length    how long the way was, in blocks
 * @param longest   the same for the corner that moved the most
 * @param factor    how much it counts, by the tolerance, 0 to 1
 * @param curve     the way of each of its points
 */
public record PieceMotion(Vector3f direction, float unit, float length, float longest, float factor, MotionCurve curve)
{
    /** A way shorter than this (blocks) is not motion. */
    private static final float STILL = 1.0E-4F;
    /** How much the centre moves next to the corner that moves the most: at the first it spins in place, from the second on it is only the centre. */
    private static final float SPIN = 0.1F;
    private static final float TRAVEL = 0.3F;
    /** How long a step has to be next to the one after it to say where the piece goes: the one with a bounce in the middle hardly moves, and looks anywhere. */
    private static final float TELLS = 0.25F;
    /** How much longer the way of a corner may be (blocks) when all of the piece goes the same way. */
    private static final float EVEN = 0.005F;

    /** @return the motion of a piece, or {@code null} when it has none */
    public static PieceMotion of(GeometryPiece piece, MotionPaths paths, MotionSettings settings)
    {
        MotionPath path = paths.get(settings);

        return settings.manual() == null ? follow(piece, path, settings) : byHand(piece, path, settings);
    }

    /** The vector is what is left behind, so the piece goes against it. */
    private static PieceMotion byHand(GeometryPiece piece, MotionPath path, MotionSettings settings)
    {
        Vector3f behind = settings.manualWorld() ? path.fromWorld(settings.manual()) : settings.manual();
        float size = behind == null ? 0F : behind.length();

        if (!(size > STILL))
        {
            return null;
        }

        Vector3f direction = new Vector3f(behind).div(-size);
        float unit = path.blocks(direction);

        /* It is written in blocks in both spaces, so a form that is drawn bigger does not make it longer */
        float length = settings.manual().length();

        return unit > STILL ? new PieceMotion(direction, unit, length, length, 1F, new MotionCurve(piece, new Vector3f(direction).mul(-length / unit))) : null;
    }

    private static PieceMotion follow(GeometryPiece piece, MotionPath path, MotionSettings settings)
    {
        if (path.end() == 0)
        {
            return null;
        }

        float corner = fastest(piece, path, path.end());

        if (!(corner > STILL))
        {
            return null;
        }

        Vector3f[] way = centre(piece, path);
        float spin = 1F - MotionTolerance.smooth((length(way, path, path.end()) / corner - SPIN) / (TRAVEL - SPIN));

        Vector3f front = spin > 0F ? front(piece) : null;

        if (spin > 0F)
        {
            GeometryPiece.Part first = piece.parts().get(0);

            for (int step = 0; step < way.length; step++)
            {
                way[step].lerp(path.at(first.bone(), front, step, new Vector3f()), spin);
            }
        }

        int end = beforeTurn(way);
        Vector3f direction = new Vector3f(way[0]).sub(way[end]);
        float size = direction.length();
        float unit = size > 0F ? path.blocks(direction.div(size)) : 0F;

        if (!(size * unit > STILL))
        {
            return null;
        }

        float time = Math.max(path.age(end), STILL);
        float longest = end == path.end() ? corner : fastest(piece, path, end);
        float turn = settings.tolerance().looksAtTurn() ? turn(piece, path, end) / time : 0F;

        float length = length(way, path, end);
        float[] clock = new float[end + 1];

        for (int step = 1; step <= end; step++)
        {
            clock[step] = step == end ? 1F : length(way, path, step) / length;
        }

        return new PieceMotion(direction, unit, length, longest, settings.tolerance().factor(longest / time, turn), new MotionCurve(piece, path, clock, front, spin));
    }

    /** How much a way turns, in radians, adding up every step. */
    static float turn(Vector3f[] way)
    {
        Vector3f after = new Vector3f();
        Vector3f before = new Vector3f();
        float turned = 0F;

        for (int step = 1; step < way.length; step++)
        {
            before.set(way[step - 1]).sub(way[step]);

            if (before.length() > STILL)
            {
                turned += after.lengthSquared() > 0F ? after.angle(before) : 0F;
                after.set(before);
            }
        }

        return turned;
    }

    /** How much the bone of the piece that turned the most did, in degrees. */
    private static float turn(GeometryPiece piece, MotionPath path, int end)
    {
        float most = 0F;

        for (GeometryPiece.Part part : piece.parts())
        {
            most = Math.max(most, path.turn(part.bone(), end));
        }

        return most;
    }

    /** The longest way of the corners of the piece, in blocks. */
    private static float fastest(GeometryPiece piece, MotionPath path, int end)
    {
        Vector3f corner = new Vector3f();
        Vector3f from = new Vector3f();
        Vector3f to = new Vector3f();
        float longest = 0F;

        for (GeometryPiece.Part part : piece.parts())
        {
            for (int i = 0; i < 8; i++)
            {
                float length = 0F;

                part.corner(i, corner);
                to.set(corner);

                for (int step = 1; step <= end; step++)
                {
                    path.at(part.bone(), corner, step, from);
                    length += path.blocks(to.sub(from));
                    to.set(from);
                }

                longest = Math.max(longest, length);
            }
        }

        return longest;
    }

    /** The way of the centre: of the one of each part, by how big the part is. */
    private static Vector3f[] centre(GeometryPiece piece, MotionPath path)
    {
        Vector3f[] way = new Vector3f[path.end() + 1];
        List<GeometryPiece.Part> parts = piece.parts();
        Vector3f centre = new Vector3f();
        Vector3f then = new Vector3f();
        float total = 0F;

        for (int step = 0; step < way.length; step++)
        {
            way[step] = new Vector3f();
        }

        for (GeometryPiece.Part part : parts)
        {
            float size = part.size();

            if (!(size > 0F))
            {
                continue;
            }

            part.centre(centre);
            total += size;

            for (int step = 0; step < way.length; step++)
            {
                way[step].add(path.at(part.bone(), centre, step, then).mul(size));
            }
        }

        for (Vector3f point : way)
        {
            point.div(Math.max(total, Float.MIN_NORMAL));
        }

        return way;
    }

    /**
     * The middle of the upper front edge of the box of the piece, seen from the bone of its first part (the limb that was chosen): it moves whatever the
     * axis of the spin is, and it stays where it is on the piece while it turns.
     */
    private static Vector3f front(GeometryPiece piece)
    {
        GeometryPiece.Part first = piece.parts().get(0);
        AABB box = first.box();
        Matrix4f back = new Matrix4f(first.matrix()).invert();
        Vector3f min = new Vector3f((float) box.x, (float) box.y, (float) box.z);
        Vector3f max = new Vector3f((float) box.maxX(), (float) box.maxY(), (float) box.maxZ());
        Vector3f corner = new Vector3f();

        if (back.isFinite())
        {
            for (GeometryPiece.Part part : piece.parts())
            {
                for (int i = 0; i < 8; i++)
                {
                    back.transformPosition(part.corner(i, corner));
                    min.min(corner);
                    max.max(corner);
                }
            }
        }

        return first.matrix().transformPosition(new Vector3f((min.x + max.x) * 0.5F, max.y, min.z));
    }

    /**
     * The last step before a sharp change of direction: more than a quarter of a turn from a step to the next one (a bounce, an arm that comes back), or
     * more than half a turn in all.
     */
    private static int beforeTurn(Vector3f[] way)
    {
        Vector3f after = new Vector3f();
        Vector3f before = new Vector3f();
        float turned = 0F;
        boolean moving = false;

        for (int step = 1; step < way.length; step++)
        {
            before.set(way[step - 1]).sub(way[step]);

            if (!(before.length() > Math.max(STILL, after.length() * TELLS)))
            {
                continue;
            }

            if (moving)
            {
                float angle = after.angle(before);

                turned += angle;

                if (angle > Math.PI * 0.5D || turned > Math.PI)
                {
                    return step - 1;
                }
            }

            after.set(before);
            moving = true;
        }

        return way.length - 1;
    }

    private static float length(Vector3f[] way, MotionPath path, int end)
    {
        Vector3f move = new Vector3f();
        float length = 0F;

        for (int step = 1; step <= end; step++)
        {
            length += path.blocks(move.set(way[step - 1]).sub(way[step]));
        }

        return length;
    }

    /** Whether all of it comes from the same place in a straight line, so one matrix says it all. */
    public boolean isStraight()
    {
        return this.longest - this.length <= EVEN && this.curve.isLine();
    }
}
