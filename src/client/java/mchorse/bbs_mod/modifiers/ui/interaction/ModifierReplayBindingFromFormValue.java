package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBindingKind;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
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

    /**
     * A binding on a channel of the entity (a replay channel such as {@code bodyYaw}): the same shape a pick of that track in a
     * film makes, so one binding means the same thing in the form editor and in a film.
     */
    public static ModifierReplayBinding createEntityChannel(String channelId)
    {
        if (channelId == null || channelId.isEmpty())
        {
            return null;
        }

        ModifierReplayBinding binding = new ModifierReplayBinding();

        binding.setKind(ModifierReplayBindingKind.NUMERIC_TRACK);
        binding.targetPath.set(channelId);
        binding.timelineFamily.set("player");
        binding.channels.set(new HashSet<>(List.of(KeyframeOverlayChannels.SCALAR)));

        return binding;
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

        IOverlayChannelProvider provider = KeyframeFactories.resolveOverlayProvider(property);

        if (provider == null)
        {
            return null;
        }

        Object sample = property.getOriginalValue();
        List<String> defaults = provider.defaultOverlayChannels(sample);
        ModifierReplayBinding binding = new ModifierReplayBinding();

        /* Stored with persistent body-part ids so reordering parts cannot retarget it. */
        binding.targetPath.set(FormPropertyPaths.toStable(form, path));
        binding.timelineFamily.set("properties");
        binding.channels.set(new HashSet<>(
            defaults == null || defaults.isEmpty()
                ? List.of(KeyframeOverlayChannels.SCALAR)
                : defaults
        ));

        if (provider == KeyframeFactories.POSE)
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
