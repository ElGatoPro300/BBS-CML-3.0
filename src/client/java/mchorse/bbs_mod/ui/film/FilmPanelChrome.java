package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.UIFilmCommitsView;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Auxiliary UI elements and dock chrome metadata for {@link UIFilmPanel}.
 */
final class FilmPanelChrome
{
    private FilmPanelChrome()
    {}

    static UIElement createEditArea()
    {
        return new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceLight());
                }

                super.render(context);

                boolean hasVisibleChild = false;

                for (IUIElement child : this.getChildren())
                {
                    if (child.isVisible())
                    {
                        hasVisibleChild = true;
                        break;
                    }
                }

                if (!hasVisibleChild && this.area.w >= 40 && this.area.h >= 40)
                {
                    FontRenderer font = context.batcher.getFont();
                    String msg = font.limitToWidth(UIKeys.FILM_WORKSPACE_INSPECTOR_EMPTY.get(), this.area.w - 10);
                    int tw = font.getWidth(msg);
                    int cx = this.area.mx();
                    int cy = this.area.my();

                    context.batcher.icon(Icons.PROPERTIES, Colors.setA(Colors.WHITE, 0.18F), cx, cy - 14, 0.5F, 0.5F);
                    context.batcher.textShadow(msg, cx - tw / 2, cy + 4, Colors.setA(Colors.WHITE, 0.35F));
                }
            }
        };
    }

    static UIElement createCursorScrollInterceptor(UIFilmPanel panel)
    {
        return new UIElement()
        {
            @Override
            protected boolean subMouseScrolled(UIContext context)
            {
                if (Window.isCtrlPressed() && !panel.isFlying())
                {
                    int magnitude = Window.isShiftPressed() ? BBSSettings.editorJump.get() : 1;
                    int newCursor = panel.getCursor() + (int) Math.copySign(magnitude, context.mouseWheel);

                    panel.setCursor(newCursor);

                    return true;
                }

                return super.subMouseScrolled(context);
            }
        };
    }

    static Icon getDockPanelIcon(String panelId)
    {
        switch (panelId)
        {
            case UIFilmPanel.PANEL_PREVIEW_ID: return Icons.VIDEO_CAMERA;
            case UIFreeCameraPanel.ID: return Icons.CAMERA;
            case UIFilmCommitsView.ID: return Icons.GRAPH;
            case UIFilmPanel.PANEL_EDIT_AREA_ID: return Icons.EDITOR;
            case UIFilmPanel.PANEL_REPLAYS_LIST_ID: return Icons.LIST;
            case UIFilmPanel.PANEL_REPLAY_PROPS_ID: return Icons.PROPERTIES;
            case UIFilmPanel.PANEL_MAIN_ID: return Icons.FRUSTUM;
            case "replayTimeline": return Icons.SCENE;
            case "actionTimeline": return Icons.ACTION;
            case UIFilmPanel.PANEL_MODIFIERS_TIMELINE_ID: return Icons.WRENCH;
            case UIFilmPanel.PANEL_VARIABLES_ID: return Icons.CURVES;
            default: return Icons.FILE;
        }
    }

    static IKey getDockPanelLabel(UIFilmPanel panel, FilmVideoWindows videoWindows, String panelId)
    {
        if ("replayTimeline".equals(panelId))
        {
            return () -> panel.replayEditor.getCategory().name().startsWith("POV")
                ? UIKeys.POV.get("title").get() : UIKeys.FILM_WORKSPACE_CHANNELS.get();
        }

        if (videoWindows != null && videoWindows.contains(panelId))
        {
            return videoWindows.label(panelId);
        }

        return FilmWorkspace.label(panelId);
    }
}
