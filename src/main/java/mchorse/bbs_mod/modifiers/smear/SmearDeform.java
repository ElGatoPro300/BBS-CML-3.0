package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * The Simple smear: the piece stands halfway along the way it came, stretched to reach both ends of it. In a straight movement its leading side stays where it
 * is. In a turn it is the pivot that stays, so a limb does not come off its joint. Zero-UI.
 */
public record SmearDeform(Matrix4f matrix) implements GeometryDeform
{
    /** Several motions, one after the other: from the one of the limb itself to the one of what everything hangs from. */
    static SmearDeform join(List<SmearPull> pulls)
    {
        if (pulls.size() == 1)
        {
            return pulls.get(0).simple();
        }

        Matrix4f all = new Matrix4f();

        for (SmearPull pull : pulls)
        {
            all.mulLocal(pull.simple().matrix);
        }

        return new SmearDeform(all);
    }

    /**
     * @param half      from where the piece is to halfway back
     * @param direction where the piece goes there, seen from where it is now, of length 1 (all the lengths are in the units of the root of the form)
     * @param length    how much longer it gets
     * @param squash    how much it gets thinner to keep its volume, 0 to 1
     * @param minWidth  the least it counts as measuring along the direction, for a piece with no thickness
     * @param pivot     the point it turns around, and how much of its motion is a turn, 0 to 1
     */
    public static SmearDeform of(GeometryPiece piece, Matrix4f half, Vector3f direction, float length, float squash, float minWidth, Vector3f pivot, float turns)
    {
        float width = Math.max(piece.max(direction) - piece.min(direction), minWidth);
        /* What is near the pivot goes nowhere, and one matrix is for all of it: it gets longer by half */
        float along = 1F + length * (1F - turns * 0.5F) / width;
        float across = 1F + ((float) (1D / Math.sqrt(along)) - 1F) * squash;
        float more = along - across;
        float x = direction.x;
        float y = direction.y;
        float z = direction.z;
        Vector3f still = piece.centre(new Vector3f());

        /* Something with no thickness is its own leading side */
        still.add(new Vector3f(direction).mul(piece.max(direction) - width * 0.5F - still.dot(direction))).lerp(pivot, turns);

        return new SmearDeform(new Matrix4f(half).translate(still).mul(new Matrix4f(
            across + more * x * x, more * x * y, more * x * z, 0F,
            more * x * y, across + more * y * y, more * y * z, 0F,
            more * x * z, more * y * z, across + more * z * z, 0F,
            0F, 0F, 0F, 1F
        )).translate(still.negate()));
    }
}
