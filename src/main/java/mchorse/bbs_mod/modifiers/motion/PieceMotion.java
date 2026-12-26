package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The way a limb came from with everything that goes with it, as one thing. The one of its centre tells it. A limb that spins in place hardly moves its centre,
 * so there it is the one of a point fixed to it, and between the two it changes little by little. How fast it goes is for {@link MotionPace} to say. Zero-UI.
 *
 * @param point   the point that tells the way, in the space of the root of the form
 * @param longest how long the way of the corner that moved the most was, in blocks
 * @param clock   how much of the way each step is at: 0 for the present, 1 for the last one that counts
 * @param turned  how much the way itself turns, in radians
 * @param steady  how much of the window it went as fast as in its fastest moment, 0 to 1: under 1 it started or stopped in it
 */
public record PieceMotion(Vector3f point, float longest, float[] clock, float turned, float steady)
{
    /** A way shorter than this (blocks) is not motion. */
    private static final float STILL = 1.0E-4F;
    /** How much the centre moves next to the corner that moves the most: at the first it spins in place, from the second on it is only the centre. */
    private static final float SPIN = 0.1F;
    private static final float TRAVEL = 0.3F;
    /** How long a step has to be next to the one after it to say where the piece goes: the one with a bounce in the middle hardly moves, and looks anywhere. */
    private static final float TELLS = 0.25F;
    /** The same for a step that has a change of direction in the middle, and looks halfway. */
    private static final float HIDES = 0.75F;
    /** How far (radians) a step may look from where the turn of the piece itself would take the one before it to be a part of that turn, and not a change of direction. */
    private static final float SPINS = 0.5F;

    /**
     * A part of the way a piece came, with no sharp change of direction in it.
     *
     * @param path the way it is a part of, from its end back
     * @param from the step of the whole way it starts at, 0 for the present
     * @param to   the one it ends at
     */
    public record Leg(PieceMotion motion, MotionPath path, int from, int to)
    {
        /**
         * How much is left of it. What came before a sharp change of direction goes away as what comes after it grows: in one frame an arm that comes back would lose all that it leaves behind, and
         * something that only stopped is still catching up with where it came from. At an even speed it takes a tick.
         *
         * @param since  how long the way of what came after it is, in blocks
         * @param window how far back it is looked at, in ticks
         * @return 1 for all of it; 0 or less when it is gone
         */
        public float left(float since, float window)
        {
            return this.from == 0 ? 1F : 1F - since / this.motion.longest() * Math.max(1F, window - 1F);
        }
    }

    /**
     * A sharp change of direction in a way, or the end of the way when there is none.
     *
     * @param end   the last step that goes as now
     * @param start the first one of what was before it; in between it hardly moved, or it turned
     */
    private record Turn(int end, int start)
    {}

    /**
     * What a piece did up to now since the last sharp change of direction, and what it did before that.
     *
     * @return the ones there are, at most two
     */
    public static List<Leg> legs(GeometryPiece piece, MotionPath path)
    {
        List<Leg> legs = new ArrayList<>();
        Vector3f[] way = wayOf(piece, path);

        if (way == null)
        {
            return legs;
        }

        Turn turn = lastTurn(way, piece, path);
        float window = path.age(path.end());
        PieceMotion last = turn.end() == 0 ? null : of(piece, path, way, turn.end(), window);

        if (last != null)
        {
            legs.add(new Leg(last, path, 0, turn.end()));
        }

        if (turn.start() < path.end())
        {
            MotionPath before = path.before(turn.start());
            Vector3f[] older = wayOf(piece, before);
            PieceMotion first = older == null ? null : of(piece, before, older, Math.max(1, lastTurn(older, piece, before).end()), window);

            if (first != null)
            {
                legs.add(new Leg(first, before, turn.start(), turn.start() + first.clock().length - 1));
            }
        }

        return legs;
    }

    /** @return how far the corner that moved the most went in all the way, in blocks */
    public static float longest(List<GeometryPiece.Part> parts, MotionPath path)
    {
        return fastest(parts, path, path.end(), new float[path.end() + 1]);
    }

    /** @return the place that tells the way of a piece, at each step, or {@code null} when it does not move */
    private static Vector3f[] wayOf(GeometryPiece piece, MotionPath path)
    {
        if (path.end() == 0)
        {
            return null;
        }

        float corner = fastest(piece.parts(), path, path.end(), new float[path.end() + 1]);

        if (!(corner > STILL))
        {
            return null;
        }

        Vector3f[] way = centre(piece, path);
        float spin = 1F - MotionTolerance.smooth((length(way, path, path.end()) / corner - SPIN) / (TRAVEL - SPIN));

        if (spin > 0F)
        {
            GeometryPiece.Part first = piece.parts().get(0);
            Vector3f front = front(piece);

            for (int step = 0; step < way.length; step++)
            {
                way[step].lerp(path.at(first.bone(), front, step, new Vector3f()), spin);
            }
        }

        return way;
    }

    /** @param window how long it was looked at, in ticks */
    private static PieceMotion of(GeometryPiece piece, MotionPath path, Vector3f[] way, int end, float window)
    {
        float[] clock = new float[end + 1];
        float longest = fastest(piece.parts(), path, end, clock);

        if (!(longest > STILL))
        {
            return null;
        }

        float speed = 0F;

        for (int step = 1; step <= end; step++)
        {
            float time = path.age(step) - path.age(step - 1);

            speed = time > 0F ? Math.max(speed, (clock[step] - clock[step - 1]) / time) : speed;
        }

        return new PieceMotion(way[0], longest, clock, turn(way, end), speed * window > 0F ? Math.min(1F, 1F / (speed * window)) : 1F);
    }

    /** How much a way turns up to a step, in radians, adding up every step. */
    private static float turn(Vector3f[] way, int end)
    {
        Vector3f after = new Vector3f();
        Vector3f before = new Vector3f();
        float turned = 0F;

        for (int step = 1; step <= end; step++)
        {
            before.set(way[step - 1]).sub(way[step]);

            if (before.length() > Math.max(STILL, after.length() * TELLS))
            {
                turned += after.lengthSquared() > 0F ? after.angle(before) : 0F;
                after.set(before);
            }
        }

        return turned;
    }

    /**
     * The longest way of the corners of some parts, in blocks.
     *
     * @param clock takes how much of the way of all of them each step is at, 0 to 1
     */
    private static float fastest(List<GeometryPiece.Part> parts, MotionPath path, int end, float[] clock)
    {
        Vector3f corner = new Vector3f();
        Vector3f from = new Vector3f();
        Vector3f to = new Vector3f();
        float longest = 0F;

        for (GeometryPiece.Part part : parts)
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
                    clock[step] += length;
                    to.set(from);
                }

                longest = Math.max(longest, length);
            }
        }

        for (int step = 1; step <= end; step++)
        {
            clock[step] = step == end ? 1F : clock[step] / Math.max(clock[end], Float.MIN_NORMAL);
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
     * The last sharp change of direction: more than a quarter of a turn from a step to the next one (a bounce, an arm that comes back). When it
     * falls in the middle of a step, that one looks halfway and hides it, but it is shorter than the ones around it, which it is not in a fast turn.
     */
    private static Turn lastTurn(Vector3f[] way, GeometryPiece piece, MotionPath path)
    {
        String bone = piece.parts().get(0).bone();
        int newerStep = 0;
        int afterStep = 0;
        Vector3f newer = new Vector3f();
        Vector3f after = new Vector3f();
        Vector3f before = new Vector3f();
        int last = 0;

        for (int step = 1; step < way.length; step++)
        {
            before.set(way[step - 1]).sub(way[step]);

            if (!(before.length() > Math.max(STILL, after.length() * TELLS)))
            {
                continue;
            }

            if (isSharp(after, before) && !spins(path, bone, after, afterStep, before, step))
            {
                return new Turn(last, step - 1);
            }

            if (isSharp(newer, before) && !spins(path, bone, newer, newerStep, before, step) && after.length() < Math.min(newer.length(), before.length()) * HIDES)
            {
                return new Turn(last - 1, last);
            }

            newer.set(after);
            newerStep = afterStep;
            after.set(before);
            afterStep = step;
            last = step;
        }

        return new Turn(way.length - 1, way.length - 1);
    }

    private static boolean isSharp(Vector3f after, Vector3f before)
    {
        return after.lengthSquared() > 0F && after.angle(before) > Math.PI * 0.5D;
    }

    /** Whether a step looks another way than an older one only because the piece turned that much between them: something that spins very fast does not bounce. */
    private static boolean spins(MotionPath path, String bone, Vector3f after, int afterStep, Vector3f before, int beforeStep)
    {
        Quaternionf turn = path.facing(bone, afterStep).mul(path.facing(bone, beforeStep).conjugate());

        return turn.transform(new Vector3f(before)).angle(after) < SPINS;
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
}
