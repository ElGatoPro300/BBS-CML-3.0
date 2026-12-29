package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.utils.AABB;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * What a deformed mesh depends on. The numbers are rounded, so two passes that work out the same thing in a slightly different way share the mesh; what is
 * lost cannot be seen. Zero-UI.
 */
public final class GeometryKey
{
    /** Parts of a unit (a block, or once) that are told apart. */
    private static final float PRECISION = 8192F;

    private int[] values = new int[32];
    private int size;

    public GeometryKey add(int value)
    {
        if (this.size == this.values.length)
        {
            this.values = Arrays.copyOf(this.values, this.size * 2);
        }

        this.values[this.size] = value;
        this.size += 1;

        return this;
    }

    public GeometryKey add(float value)
    {
        float parts = value * PRECISION;

        /* One that does not fit, or is not a number, goes as it is: rounded, all of them would be the same one */
        return this.add(Math.abs(parts) < Integer.MAX_VALUE ? Math.round(parts) : Float.floatToIntBits(value));
    }

    public GeometryKey add(boolean value)
    {
        return this.add(value ? 1 : 0);
    }

    public GeometryKey add(String value)
    {
        return this.add(value.hashCode());
    }

    public GeometryKey add(GeometryKey other)
    {
        for (int i = 0; i < other.size; i++)
        {
            this.add(other.values[i]);
        }

        return this;
    }

    public GeometryKey add(AABB value)
    {
        return this.add((float) value.x).add((float) value.y).add((float) value.z).add((float) value.w).add((float) value.h).add((float) value.d);
    }

    public GeometryKey add(Vector3f value)
    {
        return this.add(value.x).add(value.y).add(value.z);
    }

    public GeometryKey add(Matrix4f value)
    {
        for (int column = 0; column < 4; column++)
        {
            for (int row = 0; row < 3; row++)
            {
                this.add(value.get(column, row));
            }
        }

        return this;
    }

    @Override
    public boolean equals(Object object)
    {
        return this == object || object instanceof GeometryKey key && Arrays.equals(this.values, 0, this.size, key.values, 0, key.size);
    }

    @Override
    public int hashCode()
    {
        int hash = 1;

        for (int i = 0; i < this.size; i++)
        {
            hash = 31 * hash + this.values[i];
        }

        return hash;
    }
}
