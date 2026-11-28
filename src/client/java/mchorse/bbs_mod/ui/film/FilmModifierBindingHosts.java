package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierClipBindingPickHost;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierReplayBindingPickHost;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickInteraction;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

/**
 * Host adapters bridging {@link UIFilmPanel} to modifier replay/clip binding pick sessions.
 */
final class FilmModifierBindingHosts
{
    private static final String TAB_CHANNELS_ALIAS = ModifierReplayBindingPickHost.TAB_CHANNELS;

    private FilmModifierBindingHosts()
    {}

    static ModifierReplayBindingPickHost replayBindingHost(UIFilmPanel panel)
    {
        return new ModifierReplayBindingPickHost()
        {
            @Override
            public UIContext uiContext()
            {
                return panel.getContext();
            }

            @Override
            public String resolveActiveTimelineTabId()
            {
                if (panel.dock.isDockPanelActive(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID))
                {
                    return UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
                }

                if (panel.dock.isDockPanelActive(UIFilmPanel.PANEL_POV_TIMELINE_ID))
                {
                    return UIFilmPanel.PANEL_POV_TIMELINE_ID;
                }

                if (panel.dock.isDockPanelActive(TAB_CHANNELS_ALIAS))
                {
                    return TAB_CHANNELS_ALIAS;
                }

                return UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
            }

            @Override
            public void activateTimelineTab(String panelId)
            {
                String id = panelId == null || panelId.isEmpty()
                    ? UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID
                    : panelId;

                panel.dock.activateDockStackTab(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, id);
            }

            @Override
            public UIReplaysEditor.ReplayCategory getReplayCategory()
            {
                return panel.dock.isDockPanelActive(UIFilmPanel.PANEL_POV_TIMELINE_ID)
                    ? panel.povEditor.getCategory()
                    : panel.replayEditor.getCategory();
            }

            @Override
            public void setReplayCategory(UIReplaysEditor.ReplayCategory category)
            {
                if (category != null)
                {
                    if (category.isPov())
                    {
                        panel.povEditor.setCategory(category);
                    }
                    else
                    {
                        panel.replayEditor.setCategory(category);
                    }
                }
            }

            @Override
            public ModifierTrackPickInteraction getTrackPickInteraction()
            {
                return panel.modifierTrackPick;
            }
        };
    }

    static ModifierClipBindingPickHost clipBindingHost(UIFilmPanel panel)
    {
        return new ModifierClipBindingPickHost()
        {
            @Override
            public UIContext uiContext()
            {
                return panel.getContext();
            }

            @Override
            public Clips getCameraClips()
            {
                Film film = panel.getData();

                return film == null ? null : film.camera;
            }

            @Override
            public UIClipsPanel getCameraEditor()
            {
                return panel.cameraEditor;
            }

            @Override
            public String resolveActiveTimelineTabId()
            {
                if (panel.dock.isDockPanelActive(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID))
                {
                    return UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
                }

                if (panel.dock.isDockPanelActive(UIFilmPanel.PANEL_MAIN_ID))
                {
                    return UIFilmPanel.PANEL_MAIN_ID;
                }

                return UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID;
            }

            @Override
            public void focusCameraTimeline()
            {
                if (panel.editorModes != null)
                {
                    panel.editorModes.showPanel(panel.cameraEditor);
                }
            }

            @Override
            public void focusModifiersTimeline()
            {
                if (panel.editorModes != null)
                {
                    panel.editorModes.focusPanel(UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID);
                }

                panel.dock.activateDockStackTab(
                    UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID, UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID
                );
            }

            @Override
            public void pickCameraClip(Clip clip)
            {
                panel.cameraEditor.pickClip(clip);
            }

            @Override
            public void embedKeyframeEditor(UIKeyframeEditor editor)
            {
                if (editor != null)
                {
                    panel.cameraEditor.embedView(editor);
                }
            }

            @Override
            public void clearEmbedView()
            {
                panel.cameraEditor.embedView(null);
            }

            @Override
            public ModifierTrackPickInteraction getTrackPickInteraction()
            {
                return panel.modifierTrackPick;
            }

            @Override
            public void wireEmbedTrackPick(UIKeyframeEditor editor, boolean enable)
            {
                if (editor == null || editor.view == null)
                {
                    return;
                }

                if (enable)
                {
                    editor.view.trackPickHandler(sheet ->
                        panel.modifierTrackPick.tryPick(sheet)
                    );
                    editor.view.trackPickHighlight(sheet ->
                        panel.modifierTrackPick.shouldHighlight(sheet)
                    );
                    editor.view.trackPickActive(panel.modifierTrackPick::isActive);
                    editor.view.trackPickCancel(panel.modifierTrackPick::cancel);
                }
                else
                {
                    editor.view.trackPickHandler(null);
                    editor.view.trackPickHighlight(null);
                    editor.view.trackPickActive(null);
                    editor.view.trackPickCancel(null);
                }
            }
        };
    }
}
