package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.IMapSerializable;
import mchorse.bbs_mod.data.types.MapType;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * How a bone bends at a joint inside its own geometry. It belongs to the model; the angle of the moment comes from the
 * pose. Lengths are in pixels from the pivot of the bone, angles in degrees.
 */
public final class BoneBend implements IMapSerializable
{
    public static final float DEFAULT_SIZE = 4F;
    public static final float MIN_SIZE = 0.001F;
    /** The length around a sharp corner that is cut, at least and for each pixel of the size: what the corner takes changes with the angle. */
    private static final float CORNER_LENGTH = 12F;
    private static final float CORNER_RATIO = 3F;

    private static final String[] COMPONENTS = {"x", "y", "z"};

    /** The axis along the limb, which the joint cuts: 0 is X, 1 is Y, 2 is Z. */
    public int axis = 1;
    /** Whether the half that moves is the one toward the positive end of {@link #axis}. */
    public boolean positive;
    /** The position of the joint along {@link #axis}. */
    public float offset;
    /** The length of the zone that curves, centered at the joint. */
    public float size = DEFAULT_SIZE;
    /** Whether the joint is a curve. If not, both halves stay straight and meet at a corner. */
    public boolean smooth;

    /** The angle of the limb when the pose adds nothing. */
    public final Vector3f rest = new Vector3f();
    public final Vector3f min = new Vector3f(-180F);
    public final Vector3f max = new Vector3f(180F);
    /** Turns the axes of the limb into the ones of its vertices: an importer that bakes the rest rotation leaves it here. Not in the data. */
    public final Quaternionf frame = new Quaternionf();
    /** From the joint to the end of the limb, as the file of the model says it, or 0. Not in the data. */
    public float length;
    /** Whether the angle of the parent bone is added to this one. */
    public boolean inherit;

    private final boolean[] enabled = new boolean[3];
    private final boolean[] inverted = new boolean[3];

    /** Whether the limb can turn around a component (0 to 2). */
    public boolean isEnabled(int component)
    {
        return this.enabled[component];
    }

    public void setEnabled(int component, boolean enabled)
    {
        this.enabled[component] = enabled;
    }

    /** Whether the angle of a component (0 to 2) changes its sign, after the limits. */
    public boolean isInverted(int component)
    {
        return this.inverted[component];
    }

    public void setInverted(int component, boolean inverted)
    {
        this.inverted[component] = inverted;
    }

    /** The length that is cut into slices, centered at the joint. */
    public float getSpan()
    {
        return this.smooth ? this.getSize() : Math.max(CORNER_LENGTH, this.getSize() * CORNER_RATIO);
    }

    public float getSize()
    {
        return Math.max(MIN_SIZE, Math.abs(this.size));
    }

    /** The angle that is applied for an angle asked by the pose: within the limits, with its sign. */
    public float limit(int component, float angle)
    {
        float limited = Math.max(this.min.get(component), Math.min(this.max.get(component), angle));

        return this.inverted[component] ? limited * -1F : limited;
    }

    /** Whether the limb turns around any axis. */
    public boolean bends()
    {
        return this.enabled[0] || this.enabled[1] || this.enabled[2];
    }

    public BoneBend copy()
    {
        BoneBend bend = new BoneBend();

        bend.axis = this.axis;
        bend.positive = this.positive;
        bend.offset = this.offset;
        bend.size = this.size;
        bend.rest.set(this.rest);
        bend.min.set(this.min);
        bend.max.set(this.max);
        bend.frame.set(this.frame);
        bend.length = this.length;
        bend.inherit = this.inherit;
        bend.smooth = this.smooth;

        for (int i = 0; i < 3; i++)
        {
            bend.enabled[i] = this.enabled[i];
            bend.inverted[i] = this.inverted[i];
        }

        return bend;
    }

    @Override
    public boolean equals(Object object)
    {
        return this == object || object instanceof BoneBend bend
            && this.axis == bend.axis
            && this.positive == bend.positive
            && this.offset == bend.offset
            && this.size == bend.size
            && this.rest.equals(bend.rest)
            && this.min.equals(bend.min)
            && this.max.equals(bend.max)
            && this.frame.equals(bend.frame)
            && this.length == bend.length
            && this.inherit == bend.inherit
            && this.smooth == bend.smooth
            && Arrays.equals(this.enabled, bend.enabled)
            && Arrays.equals(this.inverted, bend.inverted);
    }

    @Override
    public int hashCode()
    {
        return 31 * (31 * this.axis + Float.hashCode(this.offset)) + this.rest.hashCode();
    }

    @Override
    public void toData(MapType data)
    {
        data.putInt("axis", this.axis);
        data.putBool("positive", this.positive);
        data.putFloat("offset", this.offset);
        data.putFloat("size", this.size);
        data.putBool("inherit", this.inherit);
        data.putBool("smooth", this.smooth);

        for (int i = 0; i < 3; i++)
        {
            data.putBool(COMPONENTS[i], this.enabled[i]);
            data.putBool("invert_" + COMPONENTS[i], this.inverted[i]);
        }

        data.put("rest", DataStorageUtils.vector3fToData(this.rest));
        data.put("min", DataStorageUtils.vector3fToData(this.min));
        data.put("max", DataStorageUtils.vector3fToData(this.max));
    }

    /** Reads the keys that are there; the others keep their value, so a config can be written over an imported bend. */
    @Override
    public void fromData(MapType data)
    {
        this.axis = Math.max(0, Math.min(2, data.getInt("axis", this.axis)));
        this.positive = data.getBool("positive", this.positive);
        this.offset = data.getFloat("offset", this.offset);
        this.size = data.getFloat("size", this.size);
        this.inherit = data.getBool("inherit", this.inherit);
        this.smooth = data.getBool("smooth", this.smooth);

        for (int i = 0; i < 3; i++)
        {
            this.enabled[i] = data.getBool(COMPONENTS[i], this.enabled[i]);
            this.inverted[i] = data.getBool("invert_" + COMPONENTS[i], this.inverted[i]);
        }

        this.rest.set(DataStorageUtils.vector3fFromData(data.getList("rest"), this.rest));
        this.min.set(DataStorageUtils.vector3fFromData(data.getList("min"), this.min));
        this.max.set(DataStorageUtils.vector3fFromData(data.getList("max"), this.max));
    }
}
