package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.audio.AudioRenderer;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanels;
import mchorse.bbs_mod.ui.film.controller.UIOnionSkinContextMenu;
import mchorse.bbs_mod.ui.film.gizmo.UIPlacementGizmo2D;
import mchorse.bbs_mod.ui.film.path.FilmPathDrawHost;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.film.toolbar.modes.TimelineInteractionController;
import mchorse.bbs_mod.ui.film.utils.UICameraUtils;
import mchorse.bbs_mod.ui.film.views.Passepartout;
import mchorse.bbs_mod.ui.film.views.SceneInteractionScope;
import mchorse.bbs_mod.ui.film.views.SecondarySceneRenderer;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageFolderOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.keys.KeyCodes;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.FFMpegUtils;
import mchorse.bbs_mod.utils.ScreenshotRecorder;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4fStack;
import org.joml.Vector2i;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class UIFilmPreview extends UIElement
{
    static final int TRANSPORT_HEIGHT = 24;

    private static final List<Function<UIFilmPreview, UIElement>> OVERLAYS = new ArrayList<>();

    private UIFilmPanel panel;
    private UIPlacementGizmo2D placementGizmo;

    public UIElement icons;
    public FilmGizmoToolbar gizmoToolbar;

    public UIIcon onionSkin;
    public UIIcon plause;
    public UIIcon teleport;
    public UIIcon flight;
    public UIIcon control;
    public UIIcon perspective;
    public UIIcon alignCamera;
    public UIIcon recordReplay;
    public UIIcon recordVideo;
    public UIIcon renderQueue;
    public UIIcon shaders;
    private final FilmViewportStrip strip;
    private boolean gizmoBarEnabled = true;
    private final TimelineInteractionController interactions = new TimelineInteractionController();
    private final PathDrawTool pathTool;

    public UIFilmPreview(UIFilmPanel filmPanel)
    {
        this.panel = filmPanel;
        this.pathTool = new PathDrawTool(new FilmPathDrawHost(filmPanel));
        this.placementGizmo = new UIPlacementGizmo2D(this.panel);

        UIScrollView transport = new UIScrollView(ScrollDirection.HORIZONTAL);
        transport.scroll.noScrollbar();
        transport.preRender(this::renderTransportHighlights);
        this.icons = transport;
        this.icons.row(0).scroll().height(20);
        this.icons.relative(this).x(0.5F, FilmGizmoToolbar.SIDEBAR_WIDTH / 2).y(1F, -2).anchor(0.5F, 1F);

        /* Preview buttons */
        this.onionSkin = new UIIcon(Icons.ONION_SKIN, (b) -> this.openOnionSkin());
        this.onionSkin.tooltip(UIKeys.FILM_CONTROLLER_ONION_SKIN_TITLE);
        this.plause = new UIIcon(() -> this.panel.isRunning() ? Icons.PAUSE : Icons.PLAY, (b) -> this.panel.togglePlayback());
        this.plause.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE);
        this.plause.context((menu) ->
        {
            menu.action(Icons.PLAY, UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAY_FILM, () ->
            {
                if (!this.panel.checkShowNoCamera())
                {
                    this.panel.dashboard.closeThisMenu();

                    Films.playFilm(this.panel.getData().getId(), true);
                }
            });

            menu.action(Icons.PAUSE, UIKeys.CAMERA_EDITOR_KEYS_EDITOR_FREEZE_PAUSED, !this.panel.getController().isPaused(), () ->
            {
                this.panel.getController().setPaused(!this.panel.getController().isPaused());
            });
        });
        this.teleport = new UIIcon(Icons.MOVE_TO, (b) -> this.panel.teleportToCamera());
        this.teleport.tooltip(UIKeys.FILM_TELEPORT_TITLE);
        this.teleport.context((menu) ->
        {
            menu.action(Icons.MOVE_TO, UIKeys.FILM_TELEPORT_CONTEXT_PLAYER, this.panel.playerToCamera, () -> this.panel.setPlayerToCamera(!this.panel.playerToCamera));
            menu.action(Icons.COPY, UIKeys.CAMERA_PANELS_CONTEXT_COPY_POSITION, () ->
            {
                Position current = new Position(this.panel.getCamera());

                Map<String, Double> map = new LinkedHashMap<>();

                UICameraUtils.copyPoint(map, current.point);
                UICameraUtils.copyAngle(map, current.angle);

                Window.setClipboard(UICameraUtils.mapToString(map));
            });

            Map<String, Double> map = UICameraUtils.stringToMap(Window.getClipboard());

            if (!map.isEmpty())
            {
                menu.action(Icons.PASTE, UIKeys.CAMERA_PANELS_CONTEXT_PASTE_POSITION, () ->
                {
                    Position position = new Position();
                    Point point = UICameraUtils.createPoint(map);
                    Angle angle = UICameraUtils.createAngle(map);

                    if (point != null && angle != null)
                    {
                        position.point.set(point);
                        position.angle.set(angle);
                    }

                    this.panel.cameraEditor.editClip(position);
                });
            }
        });
        this.flight = new UIIcon(Icons.PLANE, (b) -> this.panel.toggleFlight());
        this.flight.tooltip(UIKeys.CAMERA_EDITOR_KEYS_MODES_FLIGHT);
        this.control = new UIIcon(Icons.POSE, (b) -> this.panel.getController().toggleControl());
        this.control.tooltip(UIKeys.FILM_CONTROLLER_KEYS_TOGGLE_CONTROL);
        this.perspective = new UIIcon(this.panel.getController()::getOrbitModeIcon, (b) -> this.panel.getController().toggleOrbitMode());
        this.perspective.tooltip(UIKeys.FILM_CONTROLLER_KEYS_CHANGE_CAMERA_MODE);
        this.alignCamera = new UIIcon(Icons.FRUSTUM, (b) -> this.panel.getCameraRig().alignToView());
        this.alignCamera.tooltip(UIKeys.FILM_CAMERA_ALIGN);
        this.recordReplay = new UIIcon(Icons.SPHERE, (b) -> this.panel.getController().pickRecording());
        this.recordReplay.tooltip(UIKeys.FILM_REPLAY_RECORD);
        this.recordReplay.context((menu) ->
        {
            menu.action(Icons.DOWNLOAD, UIKeys.FILM_CONTROLLER_KEYS_TOGGLE_INSTANT_KEYFRAMES, this.panel.getController().isInstantKeyframes(), () ->
            {
                this.panel.getController().toggleInstantKeyframes();
            });
        });
        this.recordVideo = new UIIcon(Icons.VIDEO_CAMERA, (b) ->
        {
            if (this.panel.checkShowNoCamera())
            {
                return;
            }

            if (!FFMpegUtils.checkFFMPEG())
            {
                UIMessageOverlayPanel panel = new UIMessageOverlayPanel(UIKeys.GENERAL_WARNING, UIKeys.GENERAL_FFMPEG_ERROR_DESCRIPTION);
                UIIcon guide = new UIIcon(Icons.HELP, (bb) -> UIUtils.openWebLink(UIKeys.GENERAL_FFMPEG_ERROR_GUIDE_LINK.get()));

                guide.tooltip(UIKeys.GENERAL_FFMPEG_ERROR_GUIDE, Direction.LEFT);
                panel.icons.add(guide);

                UIOverlay.addOverlay(this.getContext(), panel);

                return;
            }

            int duration = this.panel.getData().camera.calculateDuration();
            UIFilmPanel.applyExportSizeToBBS();
            BBSRendering.scheduleAfterNextExportFrame(() ->
            {
                this.panel.recorder.startRecording(duration, BBSRendering.getTexture().id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
            });
        });
        this.recordVideo.tooltip(UIKeys.CAMERA_TOOLTIPS_RECORD);
        this.renderQueue = new UIIcon(Icons.FILM, (b) -> this.panel.openRenderQueueOverlay());
        this.renderQueue.tooltip(UIKeys.FILM_OPEN_RENDER_QUEUE);
        this.recordVideo.context((menu) ->
        {
            menu.action(Icons.CAMERA, UIKeys.FILM_SCREENSHOT, () ->
            {
                ScreenshotRecorder recorder = BBSModClient.getScreenshotRecorder();
                File output = Window.isAltPressed() ? null : recorder.getScreenshotFile();

                UIFilmPanel.applyExportSizeToBBS();
                BBSRendering.scheduleAfterNextExportFrame(() ->
                {
                    Texture texture = BBSRendering.getTexture();
                    int w = BBSRendering.getVideoWidth();
                    int h = BBSRendering.getVideoHeight();
                    recorder.takeScreenshot(output, texture.id, w, h);
                    this.panel.restorePreviewSize();

                    UIBaseMenu currentMenu = UIScreen.getCurrentMenu();
                    if (currentMenu != null)
                    {
                        UIMessageFolderOverlayPanel overlayPanel = new UIMessageFolderOverlayPanel(
                            UIKeys.FILM_SCREENSHOT_TITLE,
                            UIKeys.FILM_SCREENSHOT_DESCRIPTION,
                            recorder.getScreenshots()
                        );
                        UIOverlay.addOverlay(currentMenu.context, overlayPanel);
                    }
                });
            });

            menu.action(Icons.FILM, UIKeys.CAMERA_TOOLTIPS_OPEN_VIDEOS, () -> this.panel.recorder.openMovies());
            menu.action(Icons.FOLDER, UIKeys.FILM_OPEN_SCREENSHOTS, () -> UIUtils.openFolder(BBSModClient.getScreenshotRecorder().getScreenshots()));
            menu.action(Icons.GEAR, UIKeys.CAMERA_TOOLTIPS_OPEN_VIDEO_SETTINGS, () -> this.panel.dashboard.openSettings("video"));

            menu.action(Icons.SOUND, UIKeys.FILM_RENDER_AUDIO, this::renderAudio);
            menu.action(Icons.REFRESH, UIKeys.FILM_RESET_REPLAYS, this.panel.recorder.resetReplays, () ->
            {
                this.panel.recorder.resetReplays = !this.panel.recorder.resetReplays;
            });
        });

        this.shaders = new UIIcon(Icons.SUN, (b) -> BBSRendering.toggleIrisShaders());
        this.shaders.tooltip(UIKeys.FILM_TOGGLE_SHADERS);

        this.gizmoToolbar = new FilmGizmoToolbar(this);
        this.strip = new FilmViewportStrip(this, this.panel);
        this.strip.update();

        this.add(this.icons, this.gizmoToolbar.getRoot());

        for (Function<UIFilmPreview, UIElement> factory : OVERLAYS)
        {
            this.add(factory.apply(this));
        }
    }

    /** Puts a layer of an addon's over the preview — one that takes the mouse, not just draws. */
    public static void registerOverlay(Function<UIFilmPreview, UIElement> factory)
    {
        OVERLAYS.add(factory);
    }

    void setGizmoToolbarVisible(boolean visible)
    {
        this.gizmoToolbar.getRoot().setVisible(visible && this.gizmoBarEnabled);
    }

    /** Without the bar the viewport takes its room. */
    void setGizmoBarEnabled(boolean enabled)
    {
        if (this.gizmoBarEnabled != enabled)
        {
            this.gizmoBarEnabled = enabled;
            this.setGizmoToolbarVisible(!this.strip.areButtonsHidden());
            this.syncTransportLayout();
        }
    }

    void syncTransportLayout()
    {
        boolean hidden = this.strip != null && this.strip.areButtonsHidden();

        if (hidden)
        {
            this.icons.x(0F, 12).y(0F, 6).anchor(0F, 0F);
        }
        else
        {
            this.icons.x(0.5F, this.getLaneWidth() / 2).y(1F, -2).anchor(0.5F, 1F);
        }

        this.resize();
    }

    public void openOnionSkin()
    {
        this.getContext().replaceContextMenu(new UIOnionSkinContextMenu(this.panel, this.panel.getController().getOnionSkin()));
    }

    private void renderAudio()
    {
        Clips camera = this.panel.getData().camera;
        List<AudioClip> audioClips = camera.getClips(AudioClip.class);

        String name = StringUtils.createTimestampFilename() + ".wav";
        File videos = BBSRendering.getVideoFolder();
        UIContext context = this.getContext();
        Vector2i range = BBSSettings.editorLoop.get() ? this.panel.getLoopingRange() : new Vector2i();

        if (AudioRenderer.renderAudio(new File(videos, name), audioClips, camera.calculateDuration(), 48000, TimeUtils.toSeconds(range.x), TimeUtils.toSeconds(range.y)))
        {
            UIOverlay.addOverlay(context, new UIMessageFolderOverlayPanel(UIKeys.GENERAL_SUCCESS, UIKeys.FILM_RENDER_AUDIO_SUCCESS, videos));
        }
        else
        {
            UIOverlay.addOverlay(context, new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, UIKeys.FILM_RENDER_AUDIO_ERROR));
        }
    }

    /* Asked for while the preview is still being built, before the gizmo bar exists */
    private int getLaneWidth()
    {
        if (!this.gizmoBarEnabled || (this.strip != null && this.strip.areButtonsHidden()))
        {
            return 0;
        }

        return this.gizmoToolbar == null ? FilmGizmoToolbar.SIDEBAR_WIDTH : this.gizmoToolbar.getLaneWidth();
    }

    public int getViewportWidth()
    {
        return Math.max(1, this.area.w - this.getLaneWidth());
    }

    public int getViewportHeight()
    {
        if (this.strip != null && this.strip.areButtonsHidden())
        {
            return Math.max(1, this.area.h);
        }

        return Math.max(1, this.area.h - TRANSPORT_HEIGHT);
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        int width = 0;

        for (UIElement button : this.icons.getChildren(UIElement.class))
        {
            if (button.isVisible())
            {
                width += button.getFlex().getW();
            }
        }

        int targetW = Math.min(width, this.getViewportWidth());

        this.icons.w(targetW);

        if (this.icons.area.w != targetW)
        {
            this.icons.resize();
        }

        if (this.strip != null && this.strip.areButtonsHidden() && this.icons instanceof UIScrollView scrollView)
        {
            scrollView.scroll.scrollTo(0);
            scrollView.scroll.scrollSize = targetW;
        }
    }

    private void renderTransportHighlights(UIContext context)
    {
        if (!this.strip.areButtonsHidden() && this.strip.isShown(this.strip.getHideButton()) && this.strip.isHidingSomething())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.strip.getHideButton().area);
        }

        if (this.strip.isShown(this.shaders) && BBSRendering.isIrisShadersEnabled())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.shaders.area);
        }

        if (this.strip.isShown(this.flight) && this.panel.isFlying())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.flight.area);
        }
        if (this.strip.isShown(this.control) && this.panel.getController().isControlling())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.control.area);
        }
        if (this.strip.isShown(this.recordReplay) && this.panel.getController().isRecording())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.recordReplay.area);
        }
        if (this.strip.isShown(this.recordVideo) && this.panel.recorder.isRecording())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.recordVideo.area);
        }
        if (this.strip.isShown(this.onionSkin) && this.panel.getController().getOnionSkin().enabled.get())
        {
            UIDashboardPanels.renderHighlight(context.batcher, this.onionSkin.area);
        }

        this.recordReplay.setEnabled(BbsOpClientState.canRecord());
    }

    /** The mode that waits for a click in the viewport, if any. */
    public TimelineInteractionController getInteractions()
    {
        return this.interactions;
    }

    /** Draws a path of the replay that is edited. While it is on, the clicks are its own and there is no gizmo. */
    public PathDrawTool getPathTool()
    {
        return this.pathTool;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.interactions.keyPressed(context))
        {
            return true;
        }

        if (context.isPressed(GLFW.GLFW_KEY_ESCAPE) && this.pathTool.isActive())
        {
            this.pathTool.stop();

            return true;
        }

        return super.subKeyPressed(context);
    }

    /** What is not of the path moves the camera, and nothing else is picked meanwhile. */
    private void clickPath(UIContext context)
    {
        if (!this.pathTool.mouseClicked(context) && !this.panel.getViewNavigation().mouseClicked(context) && this.panel.getController().orbit.enabled)
        {
            this.panel.getController().orbit.start(context);
        }
    }

    /** The action safe area (90 % of the frame) and the title safe area (80 %), drawn as two frames. */
    private void renderSafeMargins(UIContext context, Area area)
    {
        int color = BBSSettings.editorSafeMarginsColor.get();

        for (float margin : new float[] {0.05F, 0.1F})
        {
            int x = Math.round(area.w * margin);
            int y = Math.round(area.h * margin);

            context.batcher.outline(area.x + x, area.y + y, area.ex() - x, area.ey() - y, color);
        }
    }

    public Area getViewport()
    {
        SceneInteractionScope scope = SecondarySceneRenderer.get().getInteraction();

        if (scope != null && scope.film == this.panel)
        {
            return scope.area;
        }

        int width = BBSRendering.getVideoWidth();
        int height = BBSRendering.getVideoHeight();
        int w = this.getViewportWidth();
        int h = this.getViewportHeight();

        Camera camera = new Camera();

        camera.copy(this.panel.getWorldCamera());
        camera.updatePerspectiveProjection(width, height);

        Vector2i size = Vectors.resize(width / (float) height, w, h);
        Area area = new Area();

        area.setSize(size.x, size.y);
        area.setPos(this.area.x + this.getLaneWidth() + (w - area.w) / 2, this.area.y + (h - area.h) / 2);

        return area;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        Area area = this.getViewport();

        /* A right click on the bare transport bar customizes it; its buttons have menus of their own */
        if (context.mouseButton == 1 && this.area.isInside(context) && context.mouseY >= this.area.y + this.getViewportHeight())
        {
            this.strip.openCustomizer();

            return true;
        }

        if (area.isInside(context) && !this.panel.isFlying() && this.interactions.click(context))
        {
            return true;
        }

        if (area.isInside(context) && !this.panel.isFlying() && this.pathTool.isActive())
        {
            this.clickPath(context);

            return true;
        }

        if (area.isInside(context))
        {
            if (this.placementGizmo.mouseClicked(context, area))
            {
                return true;
            }

            return this.panel.getViewNavigation().mouseClicked(context) || this.panel.replayEditor.clickViewport(context, area);
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.strip.update();
        this.gizmoToolbar.update();

        Texture texture = BBSRendering.getTexture();
        Area area = this.getViewport();
        Camera camera = this.panel.getCamera();

        this.panel.getViewNavigation().update(context, area);
        this.panel.copyViewportCamera(camera);
        context.batcher.flush();

        context.batcher.clip(area, context);

        if (texture != null)
        {
            context.batcher.texturedBox(texture.id, Colors.WHITE, area.x, area.y, area.w, area.h, 0, texture.height, texture.width, 0, texture.width, texture.height);
        }

        boolean showHud = BBSSettings.editorFilmOverlayVisible.get() && BBSSettings.editorViewportHudVisible.get();
        boolean showGuides = BBSSettings.editorFilmOverlayVisible.get() && BBSSettings.editorGuidesVisible.get();

        if (showHud)
        {
            this.renderCursor(context, area);
        }

        boolean needGuides = BBSSettings.editorRuleOfThirds.get()
            || BBSSettings.editorCenterLines.get()
            || BBSSettings.editorCrosshair.get()
            || BBSSettings.editorSafeMargins.get()
            || BBSSettings.editorFrameMask.get() > 0F;
        if (needGuides && showGuides)
        {
            if (BBSSettings.editorFrameMask.get() > 0F)
            {
                Passepartout.renderAspect(context.batcher, area, BBSSettings.editorFrameMask.get());
            }

            if (BBSSettings.editorRuleOfThirds.get())
            {
                int guidesColor = BBSSettings.editorGuidesColor.get();

                context.batcher.box(area.x + area.w / 3 - 1, area.y, area.x + area.w / 3, area.y + area.h, guidesColor);
                context.batcher.box(area.x + area.w - area.w / 3, area.y, area.x + area.w - area.w / 3 + 1, area.y + area.h, guidesColor);

                context.batcher.box(area.x, area.y + area.h / 3 - 1, area.x + area.w, area.y + area.h / 3, guidesColor);
                context.batcher.box(area.x, area.y + area.h - area.h / 3, area.x + area.w, area.y + area.h - area.h / 3 + 1, guidesColor);
            }

            if (BBSSettings.editorCenterLines.get())
            {
                int guidesColor = BBSSettings.editorGuidesColor.get();
                int x = area.mx();
                int y = area.my();

                context.batcher.box(area.x, y, area.ex(), y + 1, guidesColor);
                context.batcher.box(x, area.y, x + 1, area.ey(), guidesColor);
            }

            if (BBSSettings.editorCrosshair.get())
            {
                int x = area.mx() + 1;
                int y = area.my() + 1;

                context.batcher.box(x - 4, y - 1, x + 3, y, Colors.setA(Colors.WHITE, 0.5F));
                context.batcher.box(x - 1, y - 4, x, y + 3, Colors.setA(Colors.WHITE, 0.5F));
            }

            if (BBSSettings.editorSafeMargins.get())
            {
                this.renderSafeMargins(context, area);
            }
        }

        if (showHud)
        {
            /* Current window resolution label (bottom-right, same style as replay name) */
            int resW = BBSRendering.getVideoWidth();
            int resH = BBSRendering.getVideoHeight();
            String resLabel = resW + " × " + resH;
            int resLabelW = context.batcher.getFont().getWidth(resLabel);
            int resLabelH = context.batcher.getFont().getHeight();
            int resX = area.ex() - 4;
            int resY = area.ey() - resLabelH - 5;
            context.batcher.textCard(resLabel, resX - resLabelW, resY, Colors.WHITE, Colors.A50);
        }

        this.panel.getController().renderHUD(context, area);
        this.placementGizmo.render(context, area);

        context.batcher.unclip(context);

        Area a = this.icons.area;

        if (!this.strip.areButtonsHidden())
        {
            /* Keep transport visually separate from the viewport and adjacent timeline. */
            int transportY = this.area.y + this.getViewportHeight();

            context.batcher.box(this.area.x, transportY, this.area.ex(), this.area.ey(), 0xff10151e);
            context.batcher.box(this.area.x, transportY, this.area.ex(), transportY + 1, 0xff202731);
        }

        if (this.panel.getController().isControlling())
        {
            String s = UIKeys.FILM_CONTROLLER_CONTROL_MODE_TOOLTIP.format(KeyCodes.getName(Keys.FILM_CONTROLLER_TOGGLE_CONTROL.getMainKey())).get();
            int w = context.batcher.getFont().getWidth(s);
            int height = context.batcher.getFont().getHeight();

            context.batcher.textCard(s, a.mx(w), a.y - height - 5);
        }

        context.batcher.clip(this.area, context);

        if (this.strip.areButtonsHidden())
        {
            this.renderHiddenRestorePill(context);
        }

        super.render(context);
        context.batcher.unclip(context);

        if (this.pathTool.isActive() && !this.panel.isFlying())
        {
            context.batcher.clip(area, context);
            this.pathTool.render(context, area);
            context.batcher.unclip(context);
        }

        if (this.interactions.isActive())
        {
            this.interactions.renderPreview(context);
            this.interactions.renderHint(context, this.getViewport());
        }
    }

    private void renderHiddenRestorePill(UIContext context)
    {
        Area button = this.strip.getHideButton().area;
        int x1 = button.x - 6;
        int y1 = button.y - 1;
        int x2 = button.ex() + 6;
        int y2 = button.ey() + 1;
        boolean hovered = context.mouseX >= x1 && context.mouseX <= x2 && context.mouseY >= y1 && context.mouseY <= y2;

        context.batcher.dropShadow(x1, y1, x2, y2, 6, Colors.A50, 0);
        context.batcher.box(x1, y1, x2, y2, Colors.setA(0xff0b0f17, hovered ? 0.90F : 0.65F));
        context.batcher.box(x1 + 1, y1 + 1, x2 - 1, y1 + 2, Colors.setA(BBSSettings.primaryColor.get(), hovered ? 0.85F : 0.45F));
        context.batcher.outline(x1, y1, x2, y2, Colors.setA(Colors.WHITE, hovered ? 0.28F : 0.14F));
    }

    /**
     * Full-menu letterboxed blit of the film framebuffer (used when dashboard main is hidden).
     */
    public void renderMenuBackdrop(UIContext context)
    {
        Texture texture = BBSRendering.getTexture();

        if (texture == null)
        {
            return;
        }

        context.batcher.box(0, 0, context.menu.width, context.menu.height, Colors.A100);

        int w = context.menu.width;
        int h = context.menu.height;
        float aspect = BBSRendering.isCustomSize()
            ? Math.max(1, BBSRendering.getVideoWidth()) / (float) Math.max(1, BBSRendering.getVideoHeight())
            : texture.width / (float) texture.height;
        Vector2i resize = Vectors.resize(aspect, w, h);
        Area area = new Area();

        area.setSize(resize.x, resize.y);
        area.setPos((w - area.w) / 2, (h - area.h) / 2);

        context.batcher.texturedBox(texture.id, Colors.WHITE, area.x, area.y, area.w, area.h, 0, texture.height, texture.width, 0, texture.width, texture.height);
    }

    private void renderCursor(UIContext context, Area area)
    {
        net.minecraft.client.render.Camera mcCamera = MinecraftClient.getInstance().gameRenderer.getCamera();
        Matrix4fStack stack = RenderSystem.getModelViewStack();

        stack.pushMatrix();

        stack.mul(context.batcher.getContext().getMatrices().peek().getPositionMatrix());
        stack.translate(area.x + 16, area.ey() - 12, 0F);
        stack.rotate(RotationAxis.NEGATIVE_X.rotationDegrees(mcCamera.getPitch()));
        stack.rotate(RotationAxis.POSITIVE_Y.rotationDegrees(mcCamera.getYaw()));
        stack.scale(-1F, -1F, -1F);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.renderCrosshair(10);

        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    public UIPlacementGizmo2D getPlacementGizmo()
    {
        return this.placementGizmo;
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        return this.getViewport().isInside(context) && this.panel.getViewNavigation().mouseScrolled(context) || super.subMouseScrolled(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.panel.getViewNavigation().mouseReleased(context);

        if (this.pathTool.isActive())
        {
            this.pathTool.mouseReleased(context);
        }

        if (this.placementGizmo.mouseReleased(context))
        {
            return true;
        }

        return super.subMouseReleased(context);
    }
}
