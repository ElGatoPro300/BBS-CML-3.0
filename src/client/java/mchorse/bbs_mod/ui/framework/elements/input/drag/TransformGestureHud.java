package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.Locale;

/**
 * On-screen HUD readout for transform gestures.
 */
public class TransformGestureHud
{
    private static final int MARGIN = 10;

    /** @param area where the message goes, at its top and centered */
    public static void render(UIContext context, TransformGesture gesture, Area area)
    {
        if (!gesture.isEditing())
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        TransformOp editOp = gesture.getOp();
        String op = (editOp == TransformOp.TRANSLATE ? UIKeys.TRANSFORMS_TRANSLATE : editOp == TransformOp.SCALE ? UIKeys.TRANSFORMS_SCALE : UIKeys.TRANSFORMS_ROTATE).get();
        String target = targetLabel(gesture);
        String space = spaceLabel(gesture);

        int gap = 2;
        int rowWidth = font.getWidth(op) + 5 + gap + font.getWidth(target) + 5;

        if (space != null)
        {
            rowWidth += gap + font.getWidth(space) + 5;
        }

        int x = area.mx(rowWidth) + 3;
        int y = area.y + MARGIN;

        context.batcher.textCard(op, x, y, Colors.WHITE, BBSSettings.primaryColor(Colors.A100));
        x += font.getWidth(op) + 5 + gap;
        context.batcher.textCard(target, x, y, targetColor(gesture), Colors.A75);

        if (space != null)
        {
            x += font.getWidth(target) + 5 + gap;
            context.batcher.textCard(space, x, y, Colors.WHITE, Colors.A75);
        }

        String numericLabel = null;
        Axis axis = gesture.getAxis();
        Axis axis2 = gesture.getAxis2();

        if (axis != null)
        {
            Vector3f v = liveValue(gesture);
            float val = axis == Axis.X ? v.x : (axis == Axis.Y ? v.y : v.z);

            if (editOp == TransformOp.ROTATE)
            {
                val = MathUtils.toDeg(val);
            }

            String valueLabel = String.format(Locale.US, "%.2f", val);

            if (axis2 != null)
            {
                float val2 = axis2 == Axis.X ? v.x : (axis2 == Axis.Y ? v.y : v.z);

                if (editOp == TransformOp.ROTATE)
                {
                    val2 = MathUtils.toDeg(val2);
                }

                valueLabel += ", " + String.format(Locale.US, "%.2f", val2);
            }

            String cursorLabel = gesture.isNumericActive()
                ? gesture.numericDisplay() + " (" + valueLabel + ")"
                : valueLabel;

            if (gesture.isNumericActive())
            {
                numericLabel = cursorLabel;
            }

            context.batcher.textCard(cursorLabel, context.mouseX + 12, context.mouseY + 12, Colors.WHITE, Colors.A50);
        }
        else if (gesture.isNumericActive())
        {
            DragStrategy strategy = gesture.getStrategy();
            String prefix = strategy == null ? "" : strategy.numericPrefix();

            numericLabel = prefix + gesture.numericDisplay() + "°";

            context.batcher.textCard(numericLabel, context.mouseX + 12, context.mouseY + 12, Colors.WHITE, Colors.A50);
        }

        if (numericLabel != null)
        {
            int nx = area.mx(font.getWidth(numericLabel));
            int ny = y + font.getHeight() + 8;

            context.batcher.textCard(numericLabel, nx, ny, Colors.WHITE, BBSSettings.primaryColor(Colors.A100));
        }
    }

    private static String targetLabel(TransformGesture gesture)
    {
        DragStrategy strategy = gesture.getStrategy();
        String special = strategy == null ? null : strategy.editingTargetLabel();

        if (special != null)
        {
            return special;
        }

        if (gesture.getOp() == TransformOp.SCALE && gesture.isScaleAll())
        {
            return "XYZ";
        }

        Axis axis = gesture.getAxis();
        String label = axis == null ? "" : axis.name();

        if (gesture.getAxis2() != null)
        {
            label += gesture.getAxis2().name();
        }

        return label;
    }

    private static int targetColor(TransformGesture gesture)
    {
        Axis axis = gesture.getAxis();
        boolean singleAxis = axis != null && gesture.getAxis2() == null
            && !gesture.isScreenTranslate()
            && !(gesture.getOp() == TransformOp.SCALE && gesture.isScaleAll());

        if (!singleAxis)
        {
            return Colors.WHITE;
        }

        if (axis == Axis.X)
        {
            return Colors.A100 | Colors.RED;
        }

        if (axis == Axis.Y)
        {
            return Colors.A100 | Colors.GREEN;
        }

        return Colors.A100 | Colors.BLUE;
    }

    private static String spaceLabel(TransformGesture gesture)
    {
        if (gesture.getOp() == TransformOp.SCALE)
        {
            return null;
        }

        return gesture.space().label.get();
    }

    private static Vector3f liveValue(TransformGesture gesture)
    {
        Transform transform = gesture.transform();

        if (transform == null)
        {
            return new Vector3f();
        }

        TransformOp op = gesture.getOp();

        if (op == TransformOp.SCALE)
        {
            return transform.scale;
        }
        else if (op == TransformOp.ROTATE)
        {
            return transform.rotationMode == Transform.RotationMode.QUATERNION
                ? transform.getEulerRotation(new Vector3f())
                : transform.rotate;
        }

        return transform.translate;
    }
}
