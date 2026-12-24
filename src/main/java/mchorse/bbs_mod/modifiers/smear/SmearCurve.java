package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryPoints;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;
import mchorse.bbs_mod.modifiers.motion.PieceMotion;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The Curved smear: each point slides back along the way it came, the ones of the leading side nothing and the ones of the trailing side all of it. Which side
 * is the leading one is told by where the whole piece goes now. A piece that spins in place has two halves that go to opposite sides, and there each half has its
 * own. In a straight movement it is the same as {@link SmearDeform}. Zero-UI.
 */
public final class SmearCurve implements MeshDeform
{
    /** Places of the way that are worked out; between two of them it is straight. */
    private static final int STEPS = 16;
    /** The most parts an edge is cut into to follow the way. */
    private static final int MAX_PARTS = 8;
    /** How far from the curve an edge may be, in blocks: a third of a texel. */
    private static final float TOLERANCE = 0.02F;
    /** How many times more an edge strays in a spin, where each side has its own leading one. */
    private static final float SPIN_STRAYS = 1F;
    /** A way shorter than this, in the units of the root, is none. */
    private static final float STILL = 1.0E-7F;
    /** In a spin, a point that is up to about 48 degrees off the direction of the piece goes fully its way. */
    private static final float SAME_WAY = 1.5F;
    /** What goes against the piece gets shorter: this much of it at most, or it would turn inside out. */
    private static final float CLOSED = 0.8F;
    /** Numbers of a matrix that moves points. */
    private static final int SIZE = 12;

    /**
     * The parameters, for one piece.
     *
     * @param part     how much of the way is gone back along; over 1 it goes on
     * @param lead     how much of the smear goes in front instead, 0 to 1
     * @param squash   how much it gets thinner to keep its volume, 0 to 1
     * @param minWidth the least the piece counts as measuring, in the units of the root
     */
    public record Shape(float part, float lead, float squash, float minWidth, SmearNoise noise)
    {}

    /** A bone of the piece. */
    private static final class Bone
    {
        /** From the root to its faces at rest, and how many times bigger they are drawn. */
        private Matrix4f toRest;
        private float scale;
        /** Where its points were at each place of the way, one matrix after the other; made when it is moved. */
        private float[] way;
    }

    private final PieceMotion motion;
    private final Shape shape;
    private final Matrix4f nearest;
    private final Vector3f goes;
    private final float spin;
    private final Vector3f centre;
    /** The leading side, measured from the root, and how much the piece measures from there back. */
    private final float front;
    private final float width;
    private final Map<String, Bone> bones = new HashMap<>();
    private final int steps;
    /** How many parts a unit of an edge needs. */
    private final float density;
    private GeometryKey key;

    private static void write(Matrix4f matrix, float[] out, int at)
    {
        for (int i = 0; i < SIZE; i++)
        {
            out[at + i] = matrix.get(i / 3, i % 3);
        }
    }

    private static float along(float[] matrix, int at, int axis, float x, float y, float z)
    {
        return matrix[at + axis] * x + matrix[at + 3 + axis] * y + matrix[at + 6 + axis] * z + matrix[at + 9 + axis];
    }

    /** @param nearest the matrix that is the most alike, for what cannot move its points */
    public SmearCurve(GeometryPiece piece, PieceMotion motion, Shape shape, Matrix4f nearest)
    {
        this.motion = motion;
        this.shape = shape;
        this.nearest = nearest;
        this.centre = piece.centre(new Vector3f());
        this.goes = motion.curve().goes();
        this.spin = motion.curve().spin();
        this.front = piece.max(this.goes);
        this.width = Math.max(this.front - piece.min(this.goes), shape.minWidth());
        this.steps = motion.isStraight() ? 1 : STEPS;

        for (GeometryPiece.Part part : piece.parts())
        {
            /* The first one is the faces of the bone; the others are what it wears and holds */
            this.bones.computeIfAbsent(part.bone(), (name) ->
            {
                Bone bone = new Bone();
                Vector3f scale = part.matrix().getScale(new Vector3f());

                bone.toRest = new Matrix4f(part.matrix()).invert();
                bone.scale = Math.max(scale.x, Math.max(scale.y, scale.z));

                return bone;
            });
        }

        /* An edge as long as the piece strays by an eighth of the way for each radian it turns, and by a quarter of itself, as it turns while it goes */
        float turn = motion.curve().bend() * shape.part();
        float strays = this.steps == 1 ? 0F : turn * (motion.longest() * shape.part() + 2F * this.width * motion.unit()) * (1F + SPIN_STRAYS * this.spin) / (8F * TOLERANCE);

        /* In steps of a half more, so a mesh is not cut again in every frame */
        this.density = strays > 0F ? (float) Math.pow(2D, Math.ceil(Math.log(strays) / Math.log(2D)) * 0.5D) / this.width : 0F;
    }

    @Override
    public Matrix4f nearest()
    {
        return this.nearest;
    }

    @Override
    public int cuts(GeometryEdge edge)
    {
        return Math.max(this.cuts(edge.boneA(), edge.length()), this.cuts(edge.boneB(), edge.length()));
    }

    private int cuts(String name, float length)
    {
        Bone bone = this.bones.get(name);

        if (bone == null)
        {
            return 1;
        }

        int curve = (int) Math.min(MAX_PARTS, Math.ceil(length * bone.scale * this.density));

        return this.shape.noise().isNone() ? curve : Math.max(curve, (int) Math.ceil(length / this.shape.noise().size()));
    }

    @Override
    public void move(GeometryPoints points)
    {
        Bone bone = this.bones.get(points.bone());

        /* A bone with nothing drawn is in no piece */
        if (bone == null)
        {
            return;
        }

        float[] way = this.wayOf(points.bone(), bone);
        float[] positions = points.positions();
        boolean even = this.shape.noise().isNone() || !bone.toRest.isFinite();

        for (int i = 0; i < positions.length; i += 3)
        {
            this.move(positions, i, way, even ? 1F : this.keep(bone, positions[i], positions[i + 1], positions[i + 2]));
        }
    }

    private float[] wayOf(String name, Bone bone)
    {
        if (bone.way == null)
        {
            bone.way = new float[(this.steps + 1) * SIZE];

            for (int i = 0; i <= this.steps; i++)
            {
                write(this.motion.curve().at(name, this.shape.part() * i / this.steps), bone.way, i * SIZE);
            }
        }

        return bone.way;
    }

    /** How much of its way a point keeps, by its place on the bone at rest. */
    private float keep(Bone bone, float x, float y, float z)
    {
        Vector3f rest = bone.toRest.transformPosition(new Vector3f(x, y, z));

        return this.shape.noise().keep(rest.x, rest.y, rest.z);
    }

    /** How long all the way of a point is: straight to its middle, and from there to its end. */
    private float lengthOf(float[] way, float x, float y, float z, float away)
    {
        if (this.steps == 1)
        {
            return away;
        }

        int middle = this.steps / 2 * SIZE;
        int end = this.steps * SIZE;
        float middleX = along(way, middle, 0, x, y, z);
        float middleY = along(way, middle, 1, x, y, z);
        float middleZ = along(way, middle, 2, x, y, z);

        return Vector3f.distance(x, y, z, middleX, middleY, middleZ)
            + Vector3f.distance(middleX, middleY, middleZ, along(way, end, 0, x, y, z), along(way, end, 1, x, y, z), along(way, end, 2, x, y, z));
    }

    /** @param keep how much of its way the point goes back, 0 to 1 */
    private void move(float[] positions, int at, float[] way, float keep)
    {
        float x = positions[at];
        float y = positions[at + 1];
        float z = positions[at + 2];
        float place = x * this.goes.x + y * this.goes.y + z * this.goes.z;
        float awayX = x - along(way, SIZE, 0, x, y, z);
        float awayY = y - along(way, SIZE, 1, x, y, z);
        float awayZ = z - along(way, SIZE, 2, x, y, z);
        float away = (float) Math.sqrt(awayX * awayX + awayY * awayY + awayZ * awayZ);

        /* The pivot of a turn */
        if (!(away > STILL))
        {
            return;
        }

        float same = (awayX * this.goes.x + awayY * this.goes.y + awayZ * this.goes.z) / away;
        float side = 1F + (Math.max(-1F, Math.min(1F, same * SAME_WAY)) - 1F) * this.spin;
        float back = 0.5F + ((this.front - place) / this.width - 0.5F) * side - this.shape.lead();
        float length = this.lengthOf(way, x, y, z, away);
        float closes = -same * side * length / this.width;

        if (closes > CLOSED)
        {
            keep *= CLOSED / closes;
        }

        if (this.shape.squash() > 0F)
        {
            /* It gets as thin as its own way is long, so nothing changes near the pivot */
            float close = (1F - (float) (1D / Math.sqrt(1F + length / this.width))) * this.shape.squash();
            float middle = this.centre.dot(this.goes) - place;

            /* Across the direction, to the middle of the piece */
            x += (this.centre.x - this.goes.x * middle - x) * close;
            y += (this.centre.y - this.goes.y * middle - y) * close;
            z += (this.centre.z - this.goes.z * middle - z) * close;
        }

        /* In front it goes on straight: what comes next is not known */
        if (back < 0F)
        {
            float ahead = -back * length / away;

            positions[at] = x + awayX * ahead;
            positions[at + 1] = y + awayY * ahead;
            positions[at + 2] = z + awayZ * ahead;

            return;
        }

        float step = back * this.steps * keep;
        int from = Math.min(this.steps - 1, (int) step) * SIZE;
        float part = step - from / SIZE;

        for (int axis = 0; axis < 3; axis++)
        {
            float start = along(way, from, axis, x, y, z);

            positions[at + axis] = start + (along(way, from + SIZE, axis, x, y, z) - start) * part;
        }
    }

    @Override
    public void key(GeometryKey key)
    {
        if (this.key == null)
        {
            GeometryKey own = new GeometryKey().add(this.shape.part()).add(this.shape.lead()).add(this.shape.squash()).add(this.shape.minWidth()).add(this.density).add(this.steps);

            this.shape.noise().key(own);
            this.motion.curve().key(own);

            own.add(this.goes).add(this.spin).add(this.centre).add(this.front).add(this.width);
            this.key = own;
        }

        key.add(this.key);
    }
}
