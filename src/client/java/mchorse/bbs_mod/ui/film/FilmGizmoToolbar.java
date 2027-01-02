package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.ValueGizmoToolbar;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.controller.UIGizmoSizeContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoThicknessContextMenu;
import mchorse.bbs_mod.ui.film.controller.UIGizmoTranslateSpeedContextMenu;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrawMode;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.Map;

/**
 * Film preview gizmo sidebar with scrolling controls outside the camera viewport.
 * Reuses G4 Values/menus and G5 OrderEditor overlay pattern (no TARGET).
 */
public class FilmGizmoToolbar
{
    public static final int SIDEBAR_WIDTH = 24;

    private static final int GIZMO_ICON_IDLE = Colors.setA(Colors.WHITE, 0.5F);
    private static final int GIZMO_ICON_HOVER = Colors.WHITE;

    private final UIFilmPreview preview;
    private UIElement root;
    private boolean horizontal;
    private final Map<String, UIIcon> buttonMap = new HashMap<>();

    private final UIIcon moveBtn;
    private final UIIcon scaleBtn;
    private final UIIcon rotateBtn;
    private final UIIcon combinedBtn;
    private final UIIcon topBtn;
    private final UIIcon sizeBtn;
    private final UIIcon thicknessBtn;
    private final UIIcon translateSpeedBtn;
    private final UIIcon screenClipsBtn;
    /** Only there when the replay has a path, and while it is drawn. */
    private final UIIcon pathBtn;
    private final UIIcon surfacesBtn;

    public FilmGizmoToolbar(UIFilmPreview preview)
    {
        this.preview = preview;

        this.screenClipsBtn = new UIIcon(Icons.IMAGE, (b) ->
        {
            BBSSettings.editorScreenClipGizmo.set(!BBSSettings.editorScreenClipGizmo.get());
            this.preview.getPlacementGizmo().mouseReleased(this.preview.getContext());
        });
        this.screenClipsBtn.tooltip(UIKeys.FILM_GIZMO_SCREEN_CLIPS);
        this.screenClipsBtn.activePrimary();

        this.pathBtn = new UIIcon(Icons.EDIT, (b) -> this.preview.getPathTool().toggle());
        this.pathBtn.tooltip(UIKeys.FORMS_PATH_DRAW);
        this.pathBtn.activePrimary();
        this.surfacesBtn = new UIIcon(Icons.BLOCK, (b) -> BBSSettings.editorPathSurfaces.set(!BBSSettings.editorPathSurfaces.get()));
        this.surfacesBtn.tooltip(UIKeys.FORMS_PATH_DRAW_SURFACES);
        this.surfacesBtn.activePrimary();

        this.moveBtn = this.createModeButton(Icons.ALL_DIRECTIONS, GizmoDrawMode.TRANSLATE, UIKeys.FILM_GIZMO_MOVE);
        this.scaleBtn = this.createModeButton(Icons.SCALE, GizmoDrawMode.SCALE, UIKeys.FILM_GIZMO_SCALE);
        this.rotateBtn = this.createModeButton(Icons.ARC, GizmoDrawMode.ROTATE, UIKeys.FILM_GIZMO_ROTATE);
        this.combinedBtn = this.createModeButton(Icons.SHAPES, GizmoDrawMode.COMBINED, UIKeys.FILM_GIZMO_COMBINED);
        this.topBtn = this.createModeButton(Icons.SPHERE, GizmoDrawMode.TOP, UIKeys.FILM_GIZMO_TOP);

        this.sizeBtn = new UIIcon(Icons.MAXIMIZE, (b) ->
        {
            if (this.preview.getContext() != null)
            {
                this.preview.getContext().replaceContextMenu(new UIGizmoSizeContextMenu());
            }
        });
        this.sizeBtn.tooltip(UIKeys.FILM_GIZMO_SIZE);
        this.styleIcon(this.sizeBtn);

        this.thicknessBtn = new UIIcon(Icons.LINE, (b) ->
        {
            if (this.preview.getContext() != null)
            {
                this.preview.getContext().replaceContextMenu(new UIGizmoThicknessContextMenu());
            }
        });
        this.thicknessBtn.tooltip(UIKeys.FILM_GIZMO_THICKNESS);
        this.styleIcon(this.thicknessBtn);

        this.translateSpeedBtn = new UIIcon(Icons.FORWARD, (b) ->
        {
            if (this.preview.getContext() != null)
            {
                this.preview.getContext().replaceContextMenu(new UIGizmoTranslateSpeedContextMenu());
            }
        });
        this.translateSpeedBtn.tooltip(UIKeys.FILM_GIZMO_TRANSLATE_SPEED);
        this.styleIcon(this.translateSpeedBtn);

        this.buttonMap.put(ValueGizmoToolbar.MOVE, this.moveBtn);
        this.buttonMap.put(ValueGizmoToolbar.SCALE, this.scaleBtn);
        this.buttonMap.put(ValueGizmoToolbar.ROTATE, this.rotateBtn);
        this.buttonMap.put(ValueGizmoToolbar.COMBINED, this.combinedBtn);
        this.buttonMap.put(ValueGizmoToolbar.TOP, this.topBtn);
        this.buttonMap.put(ValueGizmoToolbar.SIZE, this.sizeBtn);
        this.buttonMap.put(ValueGizmoToolbar.THICKNESS, this.thicknessBtn);
        this.buttonMap.put(ValueGizmoToolbar.TRANSLATE_SPEED, this.translateSpeedBtn);

        this.horizontal = BBSSettings.editorGizmoToolbarHorizontal.get();
        this.root = this.createRoot();

        this.rebuild();

        if (BBSSettings.editorGizmoToolbar != null)
        {
            BBSSettings.editorGizmoToolbar.postCallback((v, f) -> this.rebuild());
        }
    }

    /** The column has a lane of its own beside the viewport; the row lies over its top. */
    private UIElement createRoot()
    {
        boolean row = this.horizontal;
        UIScrollView bar = new UIScrollView(row ? ScrollDirection.HORIZONTAL : ScrollDirection.VERTICAL)
        {
            @Override
            public void render(UIContext context)
            {
                int x = FilmGizmoToolbar.this.preview.area.x;
                int y = FilmGizmoToolbar.this.preview.area.y;
                int bottom = y + FilmGizmoToolbar.this.preview.getViewportHeight();

                if (row)
                {
                    this.area.render(context.batcher, Colors.A50);
                }
                else
                {
                    context.batcher.box(x, y, x + SIDEBAR_WIDTH, bottom, 0xff10151e);
                    context.batcher.box(x + SIDEBAR_WIDTH - 1, y, x + SIDEBAR_WIDTH, bottom, 0xff202731);
                }

                FilmGizmoToolbar.this.refreshActiveStates();
                super.render(context);
            }

            @Override
            protected boolean subMouseClicked(UIContext context)
            {
                if (context.mouseButton == 1 && this.area.isInside(context))
                {
                    FilmGizmoToolbar.this.openCustomizer();
                    UIUtils.playClick();

                    return true;
                }

                return super.subMouseClicked(context);
            }
        };

        bar.scroll.noScrollbar();

        if (row)
        {
            bar.row(0).scroll().height(20);
            bar.relative(this.preview).x(2).y(2).h(20);
        }
        else
        {
            bar.column(0).scroll().vertical().stretch().height(20);
            bar.relative(this.preview).x(2).y(2).w(20).h(1F, -UIFilmPreview.TRANSPORT_HEIGHT - 4);
        }

        return bar;
    }

    /** How much of the preview the bar takes from the side of the viewport. */
    int getLaneWidth()
    {
        return this.horizontal ? 0 : SIDEBAR_WIDTH;
    }

    /** Follows the orientation setting, which can change while the editor is open. */
    void update()
    {
        PathDrawTool tool = this.preview.getPathTool();
        boolean available = tool.isAvailable();

        if (available != this.pathBtn.hasParent() || (available && tool.isActive()) != this.surfacesBtn.hasParent())
        {
            this.rebuild();
        }

        if (this.horizontal == BBSSettings.editorGizmoToolbarHorizontal.get())
        {
            return;
        }

        UIElement old = this.root;

        this.horizontal = !this.horizontal;
        this.root = this.createRoot();
        this.root.setVisible(old.isVisible());
        old.removeFromParent();
        this.preview.add(this.root);
        this.rebuild();
        this.preview.resize();
    }

    public UIElement getRoot()
    {
        return this.root;
    }

    public void rebuild()
    {
        this.root.removeAll();
        this.root.add(this.screenClipsBtn);

        if (BBSSettings.editorGizmoToolbar == null)
        {
            return;
        }

        for (String id : BBSSettings.editorGizmoToolbar.getVisibleOrder())
        {
            UIIcon button = this.buttonMap.get(id);

            if (button == null)
            {
                continue;
            }

            button.setVisible(true);
            this.root.add(button);
        }

        if (this.preview.getPathTool().isAvailable())
        {
            this.root.add(this.pathBtn);

            if (this.preview.getPathTool().isActive())
            {
                this.root.add(this.surfacesBtn);
            }
        }

        if (this.horizontal)
        {
            int width = this.root.getChildren(UIElement.class).size() * 20;

            this.root.w(Math.min(width, this.preview.area.w > 0 ? this.preview.area.w - 4 : width));
        }

        this.root.resize();
    }

    private void refreshActiveStates()
    {
        this.screenClipsBtn.active(BBSSettings.editorScreenClipGizmo.get());
        this.pathBtn.active(this.preview.getPathTool().isActive());
        this.surfacesBtn.active(BBSSettings.editorPathSurfaces.get());
        GizmoDrawMode mode = Gizmo.INSTANCE.getMode();

        this.moveBtn.active(mode == GizmoDrawMode.TRANSLATE);
        this.scaleBtn.active(mode == GizmoDrawMode.SCALE);
        this.rotateBtn.active(mode == GizmoDrawMode.ROTATE);
        this.combinedBtn.active(mode == GizmoDrawMode.COMBINED);
        this.topBtn.active(mode == GizmoDrawMode.TOP);
    }

    void openCustomizer()
    {
        if (this.preview.getContext() == null)
        {
            return;
        }

        UIOverlay.addOverlay(this.preview.getContext(), new UIFilmGizmoToolbarOverlayPanel(this::rebuild), 312, 114);
    }

    private UIIcon createModeButton(Icon icon, GizmoDrawMode mode, IKey tooltip)
    {
        UIIcon button = new UIIcon(icon, (b) ->
        {
            Gizmo.INSTANCE.setMode(mode);
            UIUtils.playClick();
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                int previous = this.iconColor;

                if (this.isActive())
                {
                    this.iconColor = GIZMO_ICON_HOVER;
                }

                super.renderSkin(context);
                this.iconColor = previous;
            }
        };

        button.tooltip(tooltip);
        this.styleIcon(button);
        button.activePrimary();

        return button;
    }

    private void styleIcon(UIIcon button)
    {
        button.iconColor(GIZMO_ICON_IDLE);
        button.hoverColor(GIZMO_ICON_HOVER);
    }
}
