package mchorse.bbs_mod.modifiers.spring;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.motion.MotionPath;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Where a {@link SpringEffect} puts a piece in one draw. Zero-UI. */
final class SpringPose
{
    /** A shorter distance (in the units of the root) says nothing. */
    private static final float NOTHING = 1.0E-5F;
    /** A form that is squeezed to nothing has no sides to light. */
    private static final float MIN_SIZE = 0.01F;

    private final SpringEffect effect;
    private final GeometryPiece piece;
    private final MotionPath path;
    private final float weight;

    /**
     * How far behind a bone is.
     *
     * @param offset how far it is from its place, in the space of the root
     * @param turn   how it is turned from how it is posed, there too
     * @param size   how many times bigger it is on each of its own axes
     */
    private record Lag(Vector3f offset, Quaternionf turn, Vector3f size)
    {}

    private record Bones(Map<String, GeometryDeform> bones, Matrix4f top) implements GeometryDeform
    {
        /** For what cannot tell the bones apart. */
        @Override
        public Matrix4f matrix()
        {
            return this.top;
        }

        @Override
        public GeometryDeform of(String bone)
        {
            return this.bones.get(bone);
        }
    }

    private record Moved(Matrix4f matrix) implements GeometryDeform
    {}

    /** How a bone is turned; the rotation of one that is mirrored is only known with the mirror taken off. */
    private static Quaternionf turnOf(Matrix4f matrix)
    {
        Matrix4f plain = matrix.determinant3x3() < 0F ? new Matrix4f(matrix).scale(-1F, 1F, 1F) : matrix;

        return plain.getNormalizedRotation(new Quaternionf());
    }

    /** The turn as an axis as long as its angle, by the short way. */
    private static Vector3f axisOf(Quaternionf turn)
    {
        float side = turn.w < 0F ? -1F : 1F;
        Vector3f axis = new Vector3f(turn.x, turn.y, turn.z).mul(side);
        float sin = axis.length();

        return sin < 1.0E-7F ? axis.mul(2F) : axis.mul((float) (2D * Math.atan2(sin, turn.w * side)) / sin);
    }

    private static Quaternionf turnBy(Vector3f axis)
    {
        float angle = axis.length();

        return angle < 1.0E-7F ? new Quaternionf() : new Quaternionf().rotationAxis(angle, axis.x / angle, axis.y / angle, axis.z / angle);
    }

    SpringPose(SpringEffect effect, GeometryPiece piece, MotionPath path)
    {
        this.effect = effect;
        this.piece = piece;
        this.path = path;
        this.weight = effect.strength() * piece.weight();
    }

    /** @return {@code null} when it is where it is posed */
    GeometryDeform deform()
    {
        String top = this.effect.limb() ? this.piece.top() : PieceReach.FORM;
        boolean chain = this.effect.limb() && this.effect.separate() && this.piece.bones().size() > 1;
        Map<String, List<GeometryPiece.Part>> hanging = this.effect.limb() && this.effect.jointed() ? this.piece.hanging(top) : Map.of();

        if (!chain)
        {
            Matrix4f matrix = this.place(top, 0, null, hanging.getOrDefault(top, List.of()));

            return matrix.equals(new Matrix4f(), NOTHING) ? null : new Moved(matrix);
        }

        Map<String, GeometryDeform> known = new HashMap<>();

        for (String bone : this.piece.bones())
        {
            this.link(bone, top, known, hanging);
        }

        return new Bones(Map.copyOf(known), known.get(top).matrix());
    }

    /** The bones are in no order, so each one looks for what it hangs from first. */
    private void link(String bone, String top, Map<String, GeometryDeform> known, Map<String, List<GeometryPiece.Part>> hanging)
    {
        List<String> up = this.piece.upFrom(bone, top);

        for (int i = up.size() - 1; i >= 0; i--)
        {
            String at = up.get(i);

            if (!known.containsKey(at))
            {
                Matrix4f above = i + 1 < up.size() && this.effect.jointed() ? known.get(up.get(i + 1)).matrix() : null;

                known.put(at, new Moved(this.place(at, up.size() - 1 - i, above, hanging.getOrDefault(at, List.of()))));
            }
        }
    }

    /**
     * @param above what is done to the bone it hangs from, whose joint it stays on, or {@code null}
     * @param parts what the limb swings, to know how long it is; none when it is moved instead
     */
    private Matrix4f place(String bone, int depth, Matrix4f above, List<GeometryPiece.Part> parts)
    {
        Matrix4f now = this.path.now(bone);
        Vector3f joint = now.getTranslation(new Vector3f());
        Lag lag = this.lag(bone, now, joint, this.effect.curve(depth));
        Vector3f to = above == null ? new Vector3f(joint) : above.transformPosition(joint, new Vector3f());
        Quaternionf turn = lag.turn;

        if (!(this.effect.limb() && this.effect.jointed()))
        {
            to.add(lag.offset);
        }
        else if (!parts.isEmpty())
        {
            Vector3f arm = new GeometryPiece(List.of(bone), parts, 1F, Map.of()).centre(new Vector3f()).sub(joint);

            if (arm.length() > NOTHING)
            {
                turn = new Quaternionf().rotationTo(arm, new Vector3f(arm).add(lag.offset)).mul(turn);
            }
        }

        Quaternionf own = turnOf(now);

        return new Matrix4f().translate(to).rotate(turn).rotate(own).scale(lag.size).rotate(own.conjugate(new Quaternionf())).translate(joint.negate(new Vector3f()));
    }

    /** Adds up every step it took, each one with what is left of it. */
    private Lag lag(String bone, Matrix4f now, Vector3f joint, SpringCurve curve)
    {
        Vector3f offset = new Vector3f();
        Vector3f turned = new Vector3f();
        Vector3f size = new Vector3f(1F);
        Vector3f measure = now.getScale(new Vector3f());
        Vector3f lastPlace = new Vector3f(joint);
        Quaternionf lastTurn = turnOf(now);
        Vector3f lastSize = new Vector3f(1F);
        boolean sized = Math.min(measure.x, Math.min(measure.y, measure.z)) > NOTHING;

        for (int step = 1; step <= this.path.end() && this.path.age(step - 1) < curve.window(); step++)
        {
            Matrix4f then = this.path.then(bone, step);
            float left = (float) curve.left(this.path.age(step - 1), this.path.age(step)) * this.weight;
            Vector3f place = then.getTranslation(new Vector3f());
            Quaternionf turn = turnOf(then);

            offset.add(new Vector3f(place).sub(lastPlace).mul(left));
            lastPlace = place;

            /* Something with no size is not turned any way */
            if (turn.isFinite() && lastTurn.isFinite())
            {
                turned.add(axisOf(new Quaternionf(turn).mul(lastTurn.conjugate(new Quaternionf()))).mul(left));
                lastTurn = turn;
            }

            if (sized)
            {
                Vector3f next = then.getScale(new Vector3f()).div(measure);

                size.add(new Vector3f(next).sub(lastSize).mul(left * this.effect.size()));
                lastSize = next;
            }
        }

        this.limit(offset.mul(this.effect.position()));

        return new Lag(offset, turnBy(turned.mul(this.effect.turn())), size.max(new Vector3f(MIN_SIZE)));
    }

    private void limit(Vector3f offset)
    {
        float blocks = this.effect.maxDistance() > 0F ? this.path.blocks(offset) : 0F;

        if (blocks > this.effect.maxDistance())
        {
            offset.mul(this.effect.maxDistance() / blocks);
        }
    }
}
