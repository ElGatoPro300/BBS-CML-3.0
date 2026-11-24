package mchorse.bbs_mod.modifiers.array;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * The step of an Array: the translation of one copy to the next (relative offset times the size of the form,
 * plus the constant offset, plus the translation of the object offset) and the rotation and scale of the object
 * offset. Copy {@code i} is the step applied {@code i} times. Zero-UI.
 *
 * <p>The place of each copy is exact for the translation: it is the sum of the step, turned and scaled again at
 * every copy. The rotation of copy {@code i} is the step rotation {@code i} times and its scale the step scale to
 * the power {@code i}; that is the composition of the step with itself unless the step both rotates and scales
 * unevenly, where a shear would appear that a copy cannot draw.</p>
 */
public final class ArrayStep
{
    private final double tx;
    private final double ty;
    private final double tz;
    private final ArrayTransform object;

    private ArrayStep(double tx, double ty, double tz, ArrayTransform object)
    {
        this.tx = tx;
        this.ty = ty;
        this.tz = tz;
        this.object = object;
    }

    /**
     * @param size   size of the form in blocks (X, Y, Z)
     * @param object the object offset, or {@code null} for none
     */
    public static ArrayStep of(ArraySettings settings, double[] size, ArrayTransform object)
    {
        ArrayTransform step = object == null ? ArrayTransform.IDENTITY : object;

        return new ArrayStep(
            settings.relativeX() * size[0] + settings.constantX() + step.tx(),
            settings.relativeY() * size[1] + settings.constantY() + step.ty(),
            settings.relativeZ() * size[2] + settings.constantZ() + step.tz(),
            step
        );
    }

    /** Distance between two consecutive copies (the length of the translation of the step). */
    public double length()
    {
        return Math.sqrt(this.tx * this.tx + this.ty * this.ty + this.tz * this.tz);
    }

    /**
     * The copies a fit to a length makes: as many steps as fit in it, at least one, at most {@code max}.
     *
     * @return the count, the original included
     */
    public int fit(double length, int max)
    {
        double step = this.length();

        if (step < 1.0E-9D)
        {
            return 1;
        }

        return Math.max(1, Math.min(Math.max(1, max), (int) Math.floor(length / step + 1.0E-9D)));
    }

    /** The place of each copy, the original (the identity) first. */
    public List<ArrayTransform> placements(int count)
    {
        List<ArrayTransform> placements = new ArrayList<>(Math.max(0, count));
        Quaterniond turn = new Quaterniond().rotationXYZ(
            Math.toRadians(this.object.rx()), Math.toRadians(this.object.ry()), Math.toRadians(this.object.rz())
        );
        Quaterniond rotation = new Quaterniond();
        Vector3d euler = new Vector3d();
        Vector3d move = new Vector3d(this.tx, this.ty, this.tz);
        double x = 0D;
        double y = 0D;
        double z = 0D;
        double sx = 1D;
        double sy = 1D;
        double sz = 1D;

        for (int i = 0; i < count; i++)
        {
            rotation.getEulerAnglesXYZ(euler);
            placements.add(new ArrayTransform(
                x, y, z, Math.toDegrees(euler.x), Math.toDegrees(euler.y), Math.toDegrees(euler.z), sx, sy, sz
            ));

            x += move.x;
            y += move.y;
            z += move.z;
            move.mul(this.object.sx(), this.object.sy(), this.object.sz());
            turn.transform(move);
            rotation.premul(turn).normalize();
            sx *= this.object.sx();
            sy *= this.object.sy();
            sz *= this.object.sz();
        }

        return placements;
    }
}
