package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.ui.film.UIClipsPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

/**
 * Film host surface for Clip-modifier Add-binding (camera timeline + embed).
 */
public interface ModifierClipBindingPickHost
{
    String TAB_CAMERA = "main";
    String TAB_MODIFIERS = ModifierReplayBindingPickHost.TAB_MODIFIERS;

    UIContext uiContext();

    Clips getCameraClips();

    UIClipsPanel getCameraEditor();

    String resolveActiveTimelineTabId();

    /**
     * Activate a film dock tab. Camera uses {@link #TAB_CAMERA}; Modifiers restore
     * uses {@link #TAB_MODIFIERS} via the modifiers dock stack when needed.
     */
    void focusCameraTimeline();

    void focusModifiersTimeline();

    void pickCameraClip(Clip clip);

    void embedKeyframeEditor(UIKeyframeEditor editor);

    void clearEmbedView();

    ModifierTrackPickInteraction getTrackPickInteraction();

    /**
     * Wire / clear track-pick hooks on the active embed keyframe view.
     */
    void wireEmbedTrackPick(UIKeyframeEditor editor, boolean enable);
}
