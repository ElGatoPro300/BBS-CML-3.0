package mchorse.bbs_mod.data;

import mchorse.bbs_mod.data.types.ListType;

import org.joml.Matrix4f;
import org.joml.Vector3d;

/** Engine-independent affine matrix data used by Value-backed anchor configurations. */
public final class MatrixData
{
    private MatrixData()
    {}

    public static ListType toData(Matrix4f matrix)
    {
        ListType list = new ListType();
        for (float component : matrix.get(new float[16]))
        {
            list.addFloat(component);
        }
        return list;
    }

    public static Matrix4f fromData(ListType list)
    {
        Matrix4f matrix = new Matrix4f();
        if (list != null && list.size() == 16)
        {
            float[] components = new float[16];
            for (int i = 0; i < components.length; i++)
            {
                components[i] = list.getFloat(i);
                if (!Float.isFinite(components[i]))
                {
                    return matrix;
                }
            }
            matrix.set(components);
            if (!matrix.isAffine())
            {
                matrix.identity();
            }
        }
        return matrix;
    }

    public static ListType positionToData(Vector3d position)
    {
        ListType list = new ListType();
        list.addDouble(position.x);
        list.addDouble(position.y);
        list.addDouble(position.z);
        return list;
    }

    /** Returns null when the data does not have a finite position. */
    public static Vector3d positionFromData(ListType list)
    {
        if (list == null || list.size() != 3)
        {
            return null;
        }
        Vector3d position = new Vector3d(list.getDouble(0), list.getDouble(1), list.getDouble(2));
        return position.isFinite() ? position : null;
    }
}
