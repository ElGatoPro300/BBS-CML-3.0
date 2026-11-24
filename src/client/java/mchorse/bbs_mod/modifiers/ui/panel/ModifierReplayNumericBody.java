package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.ui.ModifierReplayBindingLabels;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeOverlayChannels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Mounts and persists the numeric/form-value channel toggles and compact weight chrome
 * for {@link UIModifierReplayBindingRow}.
 */
final class ModifierReplayNumericBody
{
    private final UIModifierReplayBindingRow row;
    private final ModifierReplayBinding binding;
    private final String instanceId;
    private final ModifierAnimatableSink sink;
    private final Runnable markUndo;

    ModifierReplayNumericBody(
        UIModifierReplayBindingRow row,
        ModifierReplayBinding binding,
        String instanceId,
        ModifierAnimatableSink sink,
        Runnable markUndo
    )
    {
        this.row = row;
        this.binding = binding;
        this.instanceId = instanceId;
        this.sink = sink;
        this.markUndo = markUndo;
    }

    void mount(boolean forceWeightChrome, String focusedWeightParam)
    {
        this.row.mountBindingPhaseRow();
        this.row.fields.add(UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNELS));

        List<String> options = this.numericChannelOptions();
        Set<String> selected = new HashSet<>(this.binding.channels.get());

        for (String channelId : options)
        {
            boolean on = selected.contains(channelId) || selected.contains(KeyframeOverlayChannels.SCALAR);
            String id = channelId;
            UIToggle toggle = new UIToggle(
                ModifierReplayBindingLabels.channelDisplayLabel(channelId, options),
                on,
                (b) -> this.writeChannel(id, b.getValue(), options)
            );

            toggle.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_BINDING_CHANNEL_TOGGLE_TOOLTIP, Direction.BOTTOM);
            this.row.fields.add(toggle);
        }

        this.mountCompactChannelWeight(options, selected, forceWeightChrome, focusedWeightParam);
    }

    private void mountCompactChannelWeight(List<String> options, Set<String> selected, boolean forceWeightChrome, String focusedWeightParam)
    {
        if (!this.shouldOfferCompactWeight(forceWeightChrome, focusedWeightParam) || options.isEmpty())
        {
            return;
        }

        String primary = resolveWeightChannel(options, selected, forceWeightChrome, focusedWeightParam);
        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), primary);

        this.row.mountWeightTrackpad(param, this.weightSubjectForChannel(primary));
    }

    private IKey weightSubjectForChannel(String primary)
    {
        if (KeyframeOverlayChannels.SCALAR.equals(primary))
        {
            String path = this.binding.targetPath.get();

            if (path == null || path.isEmpty())
            {
                return IKey.EMPTY;
            }

            int slash = path.lastIndexOf('/');

            return IKey.constant(slash == -1 ? path : path.substring(slash + 1));
        }

        return IKey.constant(primary == null ? "" : primary);
    }

    private static String resolveWeightChannel(List<String> options, Set<String> selected, boolean forceWeightChrome, String focusedWeightParam)
    {
        if (forceWeightChrome && focusedWeightParam.contains("/channels/"))
        {
            int slash = focusedWeightParam.lastIndexOf('/');

            if (slash != -1 && slash + 1 < focusedWeightParam.length())
            {
                return focusedWeightParam.substring(slash + 1);
            }
        }

        return resolveCompactWeightChannel(options, selected);
    }

    private static String resolveCompactWeightChannel(List<String> options, Set<String> selected)
    {
        if (selected != null && selected.contains(KeyframeOverlayChannels.SCALAR))
        {
            return KeyframeOverlayChannels.SCALAR;
        }

        if (selected != null && options != null)
        {
            for (String option : options)
            {
                if (option != null && selected.contains(option))
                {
                    return option;
                }
            }
        }

        if (options != null && !options.isEmpty())
        {
            if (options.contains(KeyframeOverlayChannels.SCALAR))
            {
                return KeyframeOverlayChannels.SCALAR;
            }

            String first = options.get(0);

            if (first != null && !first.isEmpty())
            {
                return first;
            }
        }

        return KeyframeOverlayChannels.SCALAR;
    }

    private boolean shouldOfferCompactWeight(boolean forceWeightChrome, String focusedWeightParam)
    {
        if (this.sink == null)
        {
            return false;
        }

        if (forceWeightChrome && focusedWeightParam.contains("/channels/"))
        {
            return true;
        }

        if (BBSSettings.modifiersShowCompanionTracks == null
            || !BBSSettings.modifiersShowCompanionTracks.get())
        {
            return false;
        }

        if (this.sink.getMaps() == null || this.instanceId.isEmpty())
        {
            return false;
        }

        if (BBSSettings.editorLayoutSettings == null)
        {
            return true;
        }

        return BBSSettings.editorLayoutSettings.isModifierTrackFolded(
            ModifiersConstants.modifierTrackFoldKey(this.instanceId), true
        );
    }

    private List<String> numericChannelOptions()
    {
        LinkedHashSet<String> options = new LinkedHashSet<>();
        BaseValueBasic property = this.row.resolveProperty();
        IOverlayChannelProvider provider = property == null
            ? null
            : KeyframeFactories.resolveOverlayProvider(property);
        Object runtime = property == null ? null : property.get();

        if (provider != null)
        {
            options.addAll(provider.listOverlayChannels(runtime));
        }

        for (String channel : this.binding.channels.get())
        {
            if (channel != null && !channel.isEmpty())
            {
                options.add(channel);
            }
        }

        if (options.isEmpty())
        {
            options.add(KeyframeOverlayChannels.SCALAR);
        }

        return new ArrayList<>(options);
    }

    private void writeChannel(String channelId, boolean on, List<String> options)
    {
        if (this.markUndo != null)
        {
            this.markUndo.run();
        }

        Set<String> next = new HashSet<>(this.binding.channels.get());

        if (KeyframeOverlayChannels.SCALAR.equals(channelId)
            || options.size() == 1 && options.contains(KeyframeOverlayChannels.SCALAR))
        {
            next.clear();

            if (on)
            {
                next.add(KeyframeOverlayChannels.SCALAR);
            }
        }
        else
        {
            next.remove(KeyframeOverlayChannels.SCALAR);

            if (on)
            {
                next.add(channelId);
            }
            else
            {
                next.remove(channelId);
            }
        }

        this.binding.channels.set(next);
        this.syncKeyedChannel(channelId, on, options);
    }

    private void syncKeyedChannel(String channelId, boolean on, List<String> options)
    {
        if (this.sink == null)
        {
            return;
        }

        String id = KeyframeOverlayChannels.SCALAR.equals(channelId)
            || options.size() == 1 && options.contains(KeyframeOverlayChannels.SCALAR)
            ? KeyframeOverlayChannels.SCALAR
            : channelId;
        String param = ModifierKeyframePaths.replayChannelParam(this.binding.bindingId.get(), id);

        if (param.isEmpty())
        {
            return;
        }

        if (on)
        {
            this.sink.writeFloat(param, 1F);
        }
        else
        {
            this.sink.clearFloatChannel(param);
        }
    }
}
