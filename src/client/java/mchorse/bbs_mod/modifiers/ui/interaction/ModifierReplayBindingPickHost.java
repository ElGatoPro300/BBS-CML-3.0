package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;

/**
 * Film surface for {@link ModifierReplayBindingPickSession}: dock tab focus,
 * ephemeral Channels category, and the shared track-pick interaction.
 */
public interface ModifierReplayBindingPickHost
{
    String TAB_MODIFIERS = "modifiersTimeline";
    String TAB_CHANNELS = "replayTimeline";

    UIContext uiContext();

    /**
     * Active panel id in the modifiers/Channels dock stack, or {@link #TAB_MODIFIERS}
     * when neither is active.
     */
    String resolveActiveTimelineTabId();

    void activateTimelineTab(String panelId);

    UIReplaysEditor.ReplayCategory getReplayCategory();

    void setReplayCategory(UIReplaysEditor.ReplayCategory category);

    ModifierTrackPickInteraction getTrackPickInteraction();
}
