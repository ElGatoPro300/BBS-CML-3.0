package mchorse.bbs_mod.modifiers.smear;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * What the rings of a limb lose when it bends, so it can be given back: a limb whose rings slide past each other gets thin, as a stack of cards that leans. It
 * is known at some places along its middle line, and in between it changes little by little. Zero-UI.
 */
final class SmearRings
{
    /** Places along the middle line. */
    private static final int COUNT = 16;
    /** How far from the middle line the space around it is looked at, as a part of the length of the limb. */
    private static final float NEAR = 0.01F;
    /** Turns of the search for the directions of a ring; it needs fewer. */
    private static final int TURNS = 8;
    private static final float STRAIGHT = 1.0E-6F;

    private final Vector3f start;
    private final Vector3f along;
    /** Nine numbers for each place. */
    private final float[] missing = new float[(COUNT + 1) * 9];

    /** Moves a point of the limb, in place. */
    @FunctionalInterface
    interface Move
    {
        void apply(Vector3f point);
    }

    /**
     * @param start one end of the middle line
     * @param end   the other one
     * @param move  what is done to the points around it
     */
    SmearRings(Vector3f start, Vector3f end, Move move)
    {
        this.start = start;
        this.along = new Vector3f(end).sub(start);

        float near = Math.max(this.along.length() * NEAR, STRAIGHT);
        Vector3f place = new Vector3f();
        Vector3f ahead = new Vector3f();
        Vector3f behind = new Vector3f();
        Matrix3f shape = new Matrix3f();

        for (int i = 0; i <= COUNT; i++)
        {
            place.set(this.along).mul((float) i / COUNT).add(start);

            for (int axis = 0; axis < 3; axis++)
            {
                ahead.set(place).setComponent(axis, place.get(axis) + near);
                behind.set(place).setComponent(axis, place.get(axis) - near);
                move.apply(ahead);
                move.apply(behind);
                shape.setColumn(axis, ahead.sub(behind).div(near * 2F));
            }

            this.write(shape, i * 9);
        }
    }

    /**
     * Along each of its three directions a ring gets longer or shorter by some factor. For the ones under 1, this is what takes them back to 1: they are found by
     * turning the ring until its directions stand apart (one-sided Jacobi).
     */
    private void write(Matrix3f shape, int at)
    {
        if (!shape.isFinite())
        {
            return;
        }

        Vector3f[] columns = {shape.getColumn(0, new Vector3f()), shape.getColumn(1, new Vector3f()), shape.getColumn(2, new Vector3f())};
        Vector3f[] from = {new Vector3f(1F, 0F, 0F), new Vector3f(0F, 1F, 0F), new Vector3f(0F, 0F, 1F)};

        for (int turn = 0; turn < TURNS; turn++)
        {
            boolean apart = !rotate(columns, from, 0, 1);

            apart &= !rotate(columns, from, 0, 2);
            apart &= !rotate(columns, from, 1, 2);

            if (apart)
            {
                break;
            }
        }

        for (int i = 0; i < 3; i++)
        {
            float size = columns[i].length();

            if (size >= 1F || size < STRAIGHT)
            {
                continue;
            }

            float lost = (1F - size) / size;

            for (int row = 0; row < 3; row++)
            {
                for (int column = 0; column < 3; column++)
                {
                    this.missing[at + row * 3 + column] += columns[i].get(row) * lost * from[i].get(column);
                }
            }
        }
    }

    /** @return whether the two were not apart yet */
    private static boolean rotate(Vector3f[] columns, Vector3f[] from, int a, int b)
    {
        float mixed = columns[a].dot(columns[b]);

        if (Math.abs(mixed) <= STRAIGHT * columns[a].length() * columns[b].length())
        {
            return false;
        }

        float zeta = (columns[b].lengthSquared() - columns[a].lengthSquared()) / (2F * mixed);
        float tan = Math.copySign(1F, zeta) / (Math.abs(zeta) + (float) Math.sqrt(1F + zeta * zeta));
        float cos = 1F / (float) Math.sqrt(1F + tan * tan);

        turn(columns, a, b, cos, cos * tan);
        turn(from, a, b, cos, cos * tan);

        return true;
    }

    private static void turn(Vector3f[] vectors, int a, int b, float cos, float sin)
    {
        Vector3f first = new Vector3f(vectors[a]);

        vectors[a].mul(cos).sub(vectors[b].x * sin, vectors[b].y * sin, vectors[b].z * sin);
        vectors[b].mul(cos).add(first.mul(sin));
    }

    /**
     * @param point where a point of the limb is before it is moved
     * @param dest  gets how much further from the middle line it has to be
     */
    Vector3f missing(Vector3f point, Vector3f dest)
    {
        float place = dest.set(point).sub(this.start).dot(this.along) / Math.max(this.along.lengthSquared(), Float.MIN_NORMAL);
        float step = Math.max(0F, Math.min(1F, place)) * COUNT;
        int from = Math.min(COUNT - 1, (int) step);
        float part = step - from;
        float x = dest.x - this.along.x * place;
        float y = dest.y - this.along.y * place;
        float z = dest.z - this.along.z * place;

        return dest.set(this.row(from, 0, part, x, y, z), this.row(from, 1, part, x, y, z), this.row(from, 2, part, x, y, z));
    }

    private float row(int place, int row, float part, float x, float y, float z)
    {
        int at = place * 9 + row * 3;

        return (this.missing[at] + (this.missing[at + 9] - this.missing[at]) * part) * x
            + (this.missing[at + 1] + (this.missing[at + 10] - this.missing[at + 1]) * part) * y
            + (this.missing[at + 2] + (this.missing[at + 11] - this.missing[at + 2]) * part) * z;
    }
}
