package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.ValueViewportToolbar;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** How the buttons of the viewport strip look in its order editor. */
public final class ViewportToolbarButtons
{
    private ViewportToolbarButtons()
    {}

    public static Icon getIcon(String id)
    {
        return switch (id)
        {
            case ValueViewportToolbar.HIDE_OVERLAYS -> Icons.VISIBLE;
            case ValueViewportToolbar.ONION_SKIN -> Icons.ONION_SKIN;
            case ValueViewportToolbar.TOGGLE_SHADERS -> Icons.SUN;
            case ValueViewportToolbar.PLAYBACK -> Icons.PLAY;
            case ValueViewportToolbar.RESTORE_BLOCKS -> Icons.BLOCK;
            case ValueViewportToolbar.TELEPORT -> Icons.MOVE_TO;
            case ValueViewportToolbar.FLIGHT -> Icons.PLANE;
            case ValueViewportToolbar.CONTROL -> Icons.POSE;
            case ValueViewportToolbar.PERSPECTIVE -> Icons.CAMERA;
            case ValueViewportToolbar.ALIGN_CAMERA -> Icons.FRUSTUM;
            case ValueViewportToolbar.RECORD_REPLAY -> Icons.SPHERE;
            case ValueViewportToolbar.RECORD_VIDEO -> Icons.VIDEO_CAMERA;
            case ValueViewportToolbar.RENDER_QUEUE -> Icons.FILM;
            default -> Icons.GEAR;
        };
    }

    public static IKey getTooltip(String id)
    {
        return switch (id)
        {
            case ValueViewportToolbar.HIDE_OVERLAYS -> UIKeys.FILM_PREVIEW_TOGGLE_OVERLAYS;
            case ValueViewportToolbar.ONION_SKIN -> UIKeys.FILM_CONTROLLER_ONION_SKIN_TITLE;
            case ValueViewportToolbar.TOGGLE_SHADERS -> UIKeys.FILM_TOGGLE_SHADERS;
            case ValueViewportToolbar.PLAYBACK -> UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE;
            case ValueViewportToolbar.RESTORE_BLOCKS -> UIKeys.FILM_PREVIEW_RESTORE_BLOCKS;
            case ValueViewportToolbar.TELEPORT -> UIKeys.FILM_TELEPORT_TITLE;
            case ValueViewportToolbar.FLIGHT -> UIKeys.CAMERA_EDITOR_KEYS_MODES_FLIGHT;
            case ValueViewportToolbar.CONTROL -> UIKeys.FILM_CONTROLLER_KEYS_TOGGLE_CONTROL;
            case ValueViewportToolbar.PERSPECTIVE -> UIKeys.FILM_CONTROLLER_KEYS_CHANGE_CAMERA_MODE;
            case ValueViewportToolbar.ALIGN_CAMERA -> UIKeys.FILM_CAMERA_ALIGN;
            case ValueViewportToolbar.RECORD_REPLAY -> UIKeys.FILM_REPLAY_RECORD;
            case ValueViewportToolbar.RECORD_VIDEO -> UIKeys.CAMERA_TOOLTIPS_RECORD;
            case ValueViewportToolbar.RENDER_QUEUE -> UIKeys.FILM_OPEN_RENDER_QUEUE;
            default -> IKey.constant(id);
        };
    }
}
