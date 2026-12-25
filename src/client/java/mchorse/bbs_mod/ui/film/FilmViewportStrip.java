package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueViewportToolbar;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which buttons the strip under the viewport shows and in what order, plus the two it only has as a configurable bar:
 * hiding the overlays and restoring the blocks the film broke.
 */
public final class FilmViewportStrip
{
    private final UIFilmPreview preview;
    private final Map<String, UIIcon> buttons = new LinkedHashMap<>();
    private final UIIcon hide;
    private List<String> shown = List.of();
    /** Hides the buttons themselves, until it is asked for again or the editor is reopened. */
    private boolean buttonsHidden;

    FilmViewportStrip(UIFilmPreview preview, UIFilmPanel panel)
    {
        this.preview = preview;
        this.hide = new UIIcon(() -> this.isHidingSomething() ? Icons.INVISIBLE : Icons.VISIBLE, (b) ->
        {
            if (this.buttonsHidden)
            {
                this.setButtonsHidden(false);
            }
            else if (BBSSettings.editorFilmOverlayVisible.get())
            {
                BBSSettings.editorFilmOverlayVisible.set(false);
            }
            else
            {
                BBSSettings.editorFilmOverlayVisible.set(true);

                if (!BBSSettings.editorViewportHudVisible.get() && !BBSSettings.editorGuidesVisible.get())
                {
                    BBSSettings.editorViewportHudVisible.set(true);
                    BBSSettings.editorGuidesVisible.set(true);
                }
            }
        });
        this.hide.tooltip(UIKeys.FILM_PREVIEW_TOGGLE_OVERLAYS);
        this.hide.context((menu) ->
        {
            menu.action(Icons.VISIBLE, UIKeys.FILM_HIDE_VIEWPORT_HUD, !isViewportHudVisible(), FilmViewportStrip::toggleViewportHud);
            menu.action(Icons.LAYOUT, UIKeys.FILM_HIDE_GUIDES, !isGuidesVisible(), FilmViewportStrip::toggleGuidesVisible);
            menu.action(Icons.INVISIBLE, UIKeys.FILM_HIDE_ALL, this.buttonsHidden, () -> this.setButtonsHidden(!this.buttonsHidden));
            menu.action(Icons.CAMERA, UIKeys.FILM_HIDE_CAMERA_PREVIEW, !BBSSettings.recordingCameraPreview.get(),
                () -> BBSSettings.recordingCameraPreview.set(!BBSSettings.recordingCameraPreview.get()));
            menu.action(Icons.GEAR, UIKeys.FILM_VIEWPORT_TOOLBAR_TITLE, this::openCustomizer);
            menu.action(Icons.ALL_DIRECTIONS, UIKeys.FILM_GIZMO_TOOLBAR_TITLE, () -> this.preview.gizmoToolbar.openCustomizer());
        });

        UIIcon restore = new UIIcon(Icons.BLOCK, (b) ->
        {
            panel.notifyServer(ActionState.RESTORE);
            UIUtils.playClick();
        });

        restore.tooltip(UIKeys.FILM_PREVIEW_RESTORE_BLOCKS);

        this.buttons.put(ValueViewportToolbar.HIDE_OVERLAYS, this.hide);
        this.buttons.put(ValueViewportToolbar.ONION_SKIN, preview.onionSkin);
        this.buttons.put(ValueViewportToolbar.TOGGLE_SHADERS, preview.shaders);
        this.buttons.put(ValueViewportToolbar.PLAYBACK, preview.plause);
        this.buttons.put(ValueViewportToolbar.RESTORE_BLOCKS, restore);
        this.buttons.put(ValueViewportToolbar.TELEPORT, preview.teleport);
        this.buttons.put(ValueViewportToolbar.FLIGHT, preview.flight);
        this.buttons.put(ValueViewportToolbar.CONTROL, preview.control);
        this.buttons.put(ValueViewportToolbar.PERSPECTIVE, preview.perspective);
        this.buttons.put(ValueViewportToolbar.ALIGN_CAMERA, preview.alignCamera);
        this.buttons.put(ValueViewportToolbar.RECORD_REPLAY, preview.recordReplay);
        this.buttons.put(ValueViewportToolbar.RECORD_VIDEO, preview.recordVideo);
        this.buttons.put(ValueViewportToolbar.RENDER_QUEUE, preview.renderQueue);
    }

    public static boolean isViewportHudVisible()
    {
        return BBSSettings.editorFilmOverlayVisible.get() && BBSSettings.editorViewportHudVisible.get();
    }

    public static boolean isGuidesVisible()
    {
        return BBSSettings.editorFilmOverlayVisible.get() && BBSSettings.editorGuidesVisible.get();
    }

    public static void toggleViewportHud()
    {
        boolean next = !isViewportHudVisible();

        BBSSettings.editorViewportHudVisible.set(next);

        if (next && !BBSSettings.editorFilmOverlayVisible.get())
        {
            BBSSettings.editorFilmOverlayVisible.set(true);
        }
    }

    public static void toggleGuidesVisible()
    {
        boolean next = !isGuidesVisible();

        BBSSettings.editorGuidesVisible.set(next);

        if (next && !BBSSettings.editorFilmOverlayVisible.get())
        {
            BBSSettings.editorFilmOverlayVisible.set(true);
        }
    }

    public static void toggleGuide(ValueBoolean guide)
    {
        boolean next = !guide.get();

        guide.set(next);

        if (next)
        {
            showGuides();
        }
    }

    /** Shows the part of the picture that another shape would keep, or all of it when it already does. */
    public static void toggleFrameMask(float aspect)
    {
        boolean next = BBSSettings.editorFrameMask.get() != aspect;

        BBSSettings.editorFrameMask.set(next ? aspect : 0F);

        if (next)
        {
            showGuides();
        }
    }

    private static void showGuides()
    {
        if (!BBSSettings.editorFilmOverlayVisible.get())
        {
            BBSSettings.editorFilmOverlayVisible.set(true);
        }

        if (!BBSSettings.editorGuidesVisible.get())
        {
            BBSSettings.editorGuidesVisible.set(true);
        }
    }

    /** Whether the button is in the strip, so something can be drawn around it. */
    boolean isShown(UIIcon button)
    {
        return button.getParent() == this.preview.icons && button.isVisible();
    }

    boolean areButtonsHidden()
    {
        return this.buttonsHidden;
    }

    boolean isHidingSomething()
    {
        return this.buttonsHidden
            || !BBSSettings.editorFilmOverlayVisible.get()
            || !BBSSettings.editorViewportHudVisible.get()
            || !BBSSettings.editorGuidesVisible.get();
    }

    UIIcon getHideButton()
    {
        return this.hide;
    }

    void openCustomizer()
    {
        UIContext context = this.preview.getContext();

        UIOverlay.addOverlay(context, new UIFilmViewportToolbarOverlayPanel(), 312, 114);
    }

    /** Puts the buttons the setting asks for in the strip; buttons addons added to it stay after them. */
    void update()
    {
        List<String> order = BBSSettings.editorViewportToolbar.getVisibleOrder();

        if (order.equals(this.shown))
        {
            return;
        }

        this.shown = order;

        List<IUIElement> others = new ArrayList<>(this.preview.icons.getChildren());

        others.removeAll(this.buttons.values());
        this.preview.icons.removeAll();

        for (String id : order)
        {
            UIIcon button = this.buttons.get(id);

            if (button != null && (button != this.preview.shaders || BBSRendering.isIrisPresent()))
            {
                this.preview.icons.add(button);
            }
        }

        for (IUIElement other : others)
        {
            this.preview.icons.add(other);
        }

        this.applyHidden();
        this.preview.resize();
    }

    private void setButtonsHidden(boolean hidden)
    {
        this.buttonsHidden = hidden;
        this.applyHidden();
        this.preview.syncTransportLayout();
    }

    /* The button that hides stays, as it is the way back */
    private void applyHidden()
    {
        for (UIIcon button : this.buttons.values())
        {
            button.setVisible(!this.buttonsHidden || button == this.hide);
        }

        this.preview.setGizmoToolbarVisible(!this.buttonsHidden);
    }
}
