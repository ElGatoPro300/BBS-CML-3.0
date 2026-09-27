package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Interface representing transform editor context during a drag gesture.
 */
public interface DragContext
{
    Transform transform();

    Transform cache();

    GizmoDrag drag();

    void setDrag(GizmoDrag drag);

    GizmoDrag freshHotkeyDrag();

    TransformSpace space();

    boolean isModel();

    default boolean rotationConstrained()
    {
        return false;
    }

    default boolean rotationChannelOnly()
    {
        return false;
    }

    default String targetName()
    {
        return "?";
    }

    boolean shouldSnap(TransformOp op);

    float additiveFactor(TransformOp op);

    Vector3f localTranslateVector(double factor, Axis axis);

    float sphereWorldRadius();

    void refreshFields();

    void writeTranslate(float x, float y, float z);

    void writeScale(float x, float y, float z);

    void writeRotateDeg(float xDeg, float yDeg, float zDeg);

    void writeRotationQuat(Quaternionf quat);
}
