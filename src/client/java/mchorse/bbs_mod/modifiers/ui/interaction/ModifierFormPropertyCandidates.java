package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.ArrayList;
import java.util.List;

/**
 * Form-editor PROPERTIES picker: paths that Shake can overlay.
 */
public final class ModifierFormPropertyCandidates
{
    private ModifierFormPropertyCandidates()
    {
    }

    public static List<String> collect(Form form)
    {
        List<String> out = new ArrayList<>();

        if (form == null)
        {
            return out;
        }

        for (String path : FormUtils.collectPropertyPaths(form))
        {
            if (isOverlayable(form, path))
            {
                out.add(path);
            }
        }

        return out;
    }

    public static boolean isOverlayable(Form form, String path)
    {
        if (path == null || path.isEmpty())
        {
            return false;
        }

        BaseValueBasic property = FormUtils.getProperty(form, path);

        if (property == null || !property.isVisible())
        {
            return false;
        }

        if (property instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            IKeyframeFactory factory = factoryValue.getFactory();

            return factory == KeyframeFactories.FLOAT
                || factory == KeyframeFactories.DOUBLE
                || factory == KeyframeFactories.INTEGER
                || factory == KeyframeFactories.LONG
                || factory == KeyframeFactories.BOOLEAN
                || factory == KeyframeFactories.SHAPE_KEYS
                || factory == KeyframeFactories.POSE;
        }

        Object value = property.getOriginalValue();

        return value instanceof Float
            || value instanceof Double
            || value instanceof Integer
            || value instanceof Long
            || value instanceof Boolean
            || value instanceof ShapeKeys
            || value instanceof Pose;
    }
}
