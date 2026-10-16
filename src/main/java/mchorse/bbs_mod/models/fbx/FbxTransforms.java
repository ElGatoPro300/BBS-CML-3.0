package mchorse.bbs_mod.models.fbx;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** FBX local transform evaluation, including pivot offsets and inverse post rotation. */
public final class FbxTransforms
{
    private FbxTransforms()
    {}

    public static double scalar(FbxDocument.Node object, String property, double fallback)
    {
        for (FbxDocument.Node p : object.child("Properties70").children())
        {
            if (p.text(0).equals(property) && p.properties().size() > 4) return ((Number) p.properties().get(4)).doubleValue();
        }

        return fallback;
    }

    public static Vector3f vector(FbxDocument.Node object, String property, float fallback)
    {
        for (FbxDocument.Node p : object.child("Properties70").children())
        {
            if (p.text(0).equals(property) && p.properties().size() >= 7)
            {
                return new Vector3f(((Number) p.properties().get(4)).floatValue(), ((Number) p.properties().get(5)).floatValue(), ((Number) p.properties().get(6)).floatValue());
            }
        }

        return new Vector3f(fallback);
    }

    public static String name(FbxDocument.Node object)
    {
        String name = object.text(1);
        int separator = name.indexOf("::");
        if (separator >= 0) name = name.substring(separator + 2);
        int suffix = name.indexOf('\0');

        return suffix >= 0 ? name.substring(0, suffix) : name;
    }

    public static Matrix4f local(FbxDocument.Node model, Vector3f translation, Vector3f rotation, Vector3f scale, float units)
    {
        Vector3f rotationPivot = vector(model, "RotationPivot", 0F).mul(units);
        Vector3f scalePivot = vector(model, "ScalingPivot", 0F).mul(units);
        Matrix4f result = new Matrix4f().translation(new Vector3f(translation).mul(units));
        result.translate(vector(model, "RotationOffset", 0F).mul(units)).translate(rotationPivot);
        result.mul(rotation(vector(model, "PreRotation", 0F), 0));
        result.mul(rotation(rotation, (int) scalar(model, "RotationOrder", 0D)));
        result.mul(rotation(vector(model, "PostRotation", 0F), 0).invert());
        result.translate(-rotationPivot.x, -rotationPivot.y, -rotationPivot.z);
        result.translate(vector(model, "ScalingOffset", 0F).mul(units)).translate(scalePivot).scale(scale);
        result.translate(-scalePivot.x, -scalePivot.y, -scalePivot.z);

        return result;
    }

    public static Matrix4f rotation(Vector3f degrees, int order)
    {
        float x = (float) Math.toRadians(degrees.x);
        float y = (float) Math.toRadians(degrees.y);
        float z = (float) Math.toRadians(degrees.z);

        /* FBX's Euler order names describe application order, opposite matrix multiplication order. */
        return switch (order)
        {
            case 0 -> new Matrix4f().rotateZ(z).rotateY(y).rotateX(x);
            case 1 -> new Matrix4f().rotateY(y).rotateZ(z).rotateX(x);
            case 2 -> new Matrix4f().rotateX(x).rotateZ(z).rotateY(y);
            case 3 -> new Matrix4f().rotateZ(z).rotateX(x).rotateY(y);
            case 4 -> new Matrix4f().rotateY(y).rotateX(x).rotateZ(z);
            case 5 -> new Matrix4f().rotateX(x).rotateY(y).rotateZ(z);
            default -> throw new IllegalArgumentException("Unsupported FBX rotation order");
        };
    }

    public static Matrix4f matrix(double[] values, float units)
    {
        if (values.length != 16) throw new IllegalArgumentException("Invalid FBX bind matrix");
        float[] converted = new float[16];
        for (int i = 0; i < 16; i++) converted[i] = (float) values[i];
        converted[12] *= units;
        converted[13] *= units;
        converted[14] *= units;

        return new Matrix4f().set(converted);
    }
}
