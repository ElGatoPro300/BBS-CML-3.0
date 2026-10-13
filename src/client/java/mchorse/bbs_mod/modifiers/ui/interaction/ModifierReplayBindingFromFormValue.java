package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.HashSet;
import java.util.Set;

/**
 * Builds a Replay/Properties binding from a form Value path (form editor picker).
 */
public final class ModifierReplayBindingFromFormValue
{
    private ModifierReplayBindingFromFormValue()
    {
    }

    public static ModifierReplayBinding create(Form form, String path)
    {
        if (form == null || path == null || path.isEmpty())
        {
            return null;
        }

        if (!ModifierFormPropertyCandidates.isOverlayable(form, path))
        {
            return null;
        }

        BaseValueBasic property = FormUtils.getProperty(form, path);

        if (property == null)
        {
            return null;
        }

        if (isPoseProperty(property))
        {
            ModifierReplayBinding binding = new ModifierReplayBinding();

            binding.setKind(ModifierReplayBindingKind.POSE_TRACK);
            binding.targetPath.set(path);
            binding.timelineFamily.set("properties");
            binding.channels.set(new HashSet<>(ModifierTransformComponent.SHAKE_DEFAULT_IDS));

            return binding;
        }

        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(ModifierReplayBindingKind.FORM_VALUE);
        binding.targetPath.set(path);
        binding.timelineFamily.set("properties");
        binding.channels.set(channelsFor(property));

        return binding;
    }

    private static boolean isPoseProperty(BaseValueBasic property)
    {
        if (property instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            return factoryValue.getFactory() == KeyframeFactories.POSE;
        }

        return property.getOriginalValue() instanceof Pose;
    }

    private static Set<String> channelsFor(BaseValueBasic property)
    {
        Object value = property.getOriginalValue();

        if (value instanceof ShapeKeys shapeKeys && !shapeKeys.shapeKeys.isEmpty())
        {
            return new HashSet<>(shapeKeys.shapeKeys.keySet());
        }

        if (property instanceof BaseKeyframeFactoryValue<?> factoryValue)
        {
            IKeyframeFactory factory = factoryValue.getFactory();

            if (factory == KeyframeFactories.SHAPE_KEYS && value instanceof ShapeKeys keys)
            {
                return new HashSet<>(keys.shapeKeys.keySet());
            }
        }

        return Set.of("*");
    }
}
