package mchorse.bbs_mod.graphics;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Holds the inverse of the current view rotation, mirroring the global that
 * {@code RenderSystem} maintained before 1.21.1 removed it. The world render
 * pass feeds it from the game camera, while UI model previews override it with
 * their own camera before rendering.
 */
public class InverseView
{
    private static final Matrix3f matrix = new Matrix3f();
    /**
     * The view of the world pass that is being drawn. Whether it is in the stack of the forms or in the model view of
     * the game depends on who draws them, so what is measured from the camera is placed with it.
     */
    private static final Matrix4f view = new Matrix4f();

    public static Matrix3f get()
    {
        return matrix;
    }

    public static void set(Matrix3f value)
    {
        matrix.set(value);
    }

    public static Matrix4f getView()
    {
        return view;
    }

    public static void setView(Matrix4f value)
    {
        view.set(value);
    }
}
