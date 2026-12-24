package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** The Simple smear: the piece is stretched back along one direction, and its leading side stays where it is. Zero-UI. */
public record SmearDeform(Matrix4f matrix) implements GeometryDeform
{
    /**
     * Several motions at once: how far each one takes a point is added up, so none stretches what another one left behind.
     *
     * @param pulls from the one of the limb itself to the one of what everything hangs from
     */
    static SmearDeform sum(List<SmearPull> pulls)
    {
        if (pulls.size() == 1)
        {
            return pulls.get(0).simple();
        }

        Matrix4f sum = new Matrix4f();
        Matrix4f squash = new Matrix4f();
        Matrix4f still = new Matrix4f();

        for (SmearPull pull : pulls)
        {
            sum.add4x3(pull.stretch().matrix.sub4x3(still, new Matrix4f()));

            /* What gets thinner is not added up, or two of them would turn it inside out */
            if (pull.stretch() != pull.simple())
            {
                squash.mulLocal(new Matrix4f(pull.stretch().matrix).invert().mul(pull.simple().matrix));
            }
        }

        return new SmearDeform(sum.mul(squash));
    }

    /**
     * @param direction where the piece goes, of length 1, in the space of the root of the form (all the lengths are in its units)
     * @param length    how far the trailing side is left behind
     * @param lead      how much of that length goes in front instead, 0 to 1
     * @param squash    how much it gets thinner to keep its volume, 0 to 1
     * @param minWidth  the least it counts as measuring along the direction, for a piece with no thickness
     */
    public static SmearDeform of(GeometryPiece piece, Vector3f direction, float length, float lead, float squash, float minWidth)
    {
        float front = piece.max(direction);
        float width = Math.max(front - piece.min(direction), minWidth);
        float along = 1F + length / width;
        float across = 1F + ((float) (1D / Math.sqrt(along)) - 1F) * squash;
        float more = along - across;
        float x = direction.x;
        float y = direction.y;
        float z = direction.z;

        /* Across the direction it closes on its centre; along it, on the leading side */
        Vector3f move = piece.centre(new Vector3f());
        float middle = move.dot(direction);

        move.sub(x * middle, y * middle, z * middle).mul(1F - across);
        move.add(new Vector3f(direction).mul(length * lead + front * (1F - along)));

        return new SmearDeform(new Matrix4f(
            across + more * x * x, more * x * y, more * x * z, 0F,
            more * x * y, across + more * y * y, more * y * z, 0F,
            more * x * z, more * y * z, across + more * z * z, 0F,
            move.x, move.y, move.z, 1F
        ));
    }
}
