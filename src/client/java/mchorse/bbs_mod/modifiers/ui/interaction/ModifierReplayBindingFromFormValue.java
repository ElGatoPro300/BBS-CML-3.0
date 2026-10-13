package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.HashSet;
import java.util.List;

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

        IKeyframeFactory factory = KeyframeFactories.resolveOverlayFactory(property);

        if (factory == null)
        {
            return null;
        }

        Object sample = property.getOriginalValue();
        List<String> defaults = factory.defaultOverlayChannels(sample);
        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.targetPath.set(path);
        binding.timelineFamily.set("properties");
        binding.channels.set(new HashSet<>(
            defaults == null || defaults.isEmpty()
                ? List.of(KeyframeOverlayChannels.SCALAR)
                : defaults
        ));

        if (factory == KeyframeFactories.POSE)
        {
            binding.setKind(ModifierReplayBindingKind.POSE_TRACK);
        }
        else
        {
            binding.setKind(ModifierReplayBindingKind.FORM_VALUE);
        }

        return binding;
    }
}
