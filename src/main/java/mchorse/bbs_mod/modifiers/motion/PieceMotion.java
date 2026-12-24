package mchorse.bbs_mod.modifiers.motion;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The way a piece came from, as one thing. It is the way of its centre. A piece that spins in place hardly moves its centre, so there it is the one of a
 * point fixed to it, and between the two it changes little by little. How fast it goes is for {@link MotionPace} to say. Zero-UI.
 *
 * @param direction where it goes, in the space of the root of the form, of length 1
 * @param unit      how many blocks a unit of that space is along the direction
 * @param length    how long the way was, in blocks
 * @param longest   the same for the corner that moved the most
 * @param clock     how much of the way each step is at: 0 for the present, 1 for the last one that counts
 * @param turned    how much the way itself turns, in radians
 */
public record PieceMotion(Vector3f direction, float unit, float length, float longest, float[] clock, float turned)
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
    /** Ticks: how long it takes what came before a sharp change of direction to go away. */
    private static final float FADE = 1F;
    /** Where it goes is told by the last eighth of a turn: with more of it, a limb would be pulled along itself and off its joint. */
    private static final float AIM = (float) Math.PI * 0.25F;

    /**
     * A part of the way a piece came, with no sharp change of direction in it.
     *
     * @param path  the way it is a part of, from its end back
     * @param share how much it still counts, above 0 and up to 1
     */
    public record Leg(PieceMotion motion, MotionPath path, float share)
    {}

    /**
     * A sharp change of direction in a way, or the end of the way when there is none.
     *
     * @param end   the last step that goes as now
     * @param start the first one of what was before it; in between it hardly moved, or it turned
     */
    private record Turn(int end, int start)
    {}

    /**
     * What a piece did up to now since the last sharp change of direction, and what it did before that. The second one goes away little by little, or an arm that
     * comes back would lose all of its smear in one frame.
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

        Turn turn = lastTurn(way);
        PieceMotion last = turn.end() == 0 ? null : of(piece, path, way, turn.end());

        if (last != null)
        {
            legs.add(new Leg(last, path, 1F));
        }

        float share = 1F - (path.age(turn.end()) + path.age(turn.start())) * 0.5F / FADE;

        if (turn.start() < path.end() && share > 0F)
        {
            MotionPath before = path.before(turn.start());
            Vector3f[] older = wayOf(piece, before);
            PieceMotion first = older == null ? null : of(piece, before, older, Math.max(1, lastTurn(older).end()));

            if (first != null)
            {
                legs.add(new Leg(first, before, share));
            }
        }

        return legs;
    }

    /** @return the place that tells the way of a piece, at each step, or {@code null} when it does not move */
    private static Vector3f[] wayOf(GeometryPiece piece, MotionPath path)
    {
        if (path.end() == 0)
        {
            return null;
        }

        float corner = fastest(piece, path, path.end(), new float[path.end() + 1]);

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

    private static PieceMotion of(GeometryPiece piece, MotionPath path, Vector3f[] way, int end)
    {
        Vector3f direction = new Vector3f(way[0]).sub(at(way, turnedBy(way, end, AIM)));
        float size = direction.length();
        float unit = size > 0F ? path.blocks(direction.div(size)) : 0F;

        if (!(size * unit > STILL))
        {
            return null;
        }

        /* Past half a turn it is on its way back */
        float half = turnedBy(way, end, (float) Math.PI);
        int before = (int) half;
        float length = length(way, path, before) + path.blocks(at(way, half).sub(way[before]));
        float[] clock = new float[end + 1];
        float longest = fastest(piece, path, end, clock);

        return new PieceMotion(direction, unit, length, longest, clock, turn(way, end));
    }

    /**
     * The motion a direction by hand stands for: the vector is what is left behind, so the piece goes against it.
     *
     * @return {@code null} for none
     */
    public static PieceMotion byHand(MotionPath path, MotionSettings settings)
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

        return unit > STILL ? new PieceMotion(direction, unit, length, length, new float[] {0F, 1F}, 0F) : null;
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

            if (before.length() > STILL)
            {
                turned += after.lengthSquared() > 0F ? after.angle(before) : 0F;
                after.set(before);
            }
        }

        return turned;
    }

    /** A place of a way: a step, and the part of the next one. */
    private static Vector3f at(Vector3f[] way, float place)
    {
        int step = (int) place;

        return new Vector3f(way[step]).lerp(way[Math.min(step + 1, way.length - 1)], place - step);
    }

    /** The place where a way has turned some radians, or the last one when it does not turn that much. */
    private static float turnedBy(Vector3f[] way, int end, float turn)
    {
        Vector3f after = new Vector3f();
        Vector3f before = new Vector3f();
        float turned = 0F;

        for (int step = 1; step <= end; step++)
        {
            before.set(way[step - 1]).sub(way[step]);

            if (!(before.length() > STILL))
            {
                continue;
            }

            float angle = after.lengthSquared() > 0F ? after.angle(before) : 0F;

            if (turned + angle > turn)
            {
                return step - 1 + (turn - turned) / angle;
            }

            turned += angle;
            after.set(before);
        }

        return end;
    }

    /**
     * The longest way of the corners of the piece, in blocks.
     *
     * @param clock takes how much of the way of all of them each step is at, 0 to 1
     */
    private static float fastest(GeometryPiece piece, MotionPath path, int end, float[] clock)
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
    private static Turn lastTurn(Vector3f[] way)
    {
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

            if (isSharp(after, before))
            {
                return new Turn(last, step - 1);
            }

            if (isSharp(newer, before) && after.length() < Math.min(newer.length(), before.length()) * HIDES)
            {
                return new Turn(last - 1, last);
            }

            newer.set(after);
            after.set(before);
            last = step;
        }

        return new Turn(way.length - 1, way.length - 1);
    }

    private static boolean isSharp(Vector3f after, Vector3f before)
    {
        return after.lengthSquared() > 0F && after.angle(before) > Math.PI * 0.5D;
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
