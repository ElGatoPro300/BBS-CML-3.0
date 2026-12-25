package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.graphics.window.WindowUiRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.utils.UIOrbitCamera;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import org.joml.Vector3d;
import org.joml.Vector3i;

import java.util.function.Consumer;

/**
 * Independent editable perspective over the same film. Navigation never advances its timeline.
 */
public final class UIFreeCameraPanel extends UIElement implements AutoCloseable
{
    public static final String ID = "free_camera";

    /** How much more than the picture of the camera the view shows while it is locked to it. */
    private static final float PASSEPARTOUT = 1.25F;
    private static final float MIN_FOV = MathUtils.toRad(1F);
    private static final float MAX_FOV = MathUtils.toRad(170F);

    private final UIFilmPanel film;
    private final UIOrbitCamera navigation = new UIOrbitCamera();
    private final Position pose = new Position();
    private final Area viewport = new Area();
    private final FreeViewInteraction interaction;
    private final UIToggle enabled;
    private final Consumer<SceneContext> scene;
    private SecondarySceneView view;
    private int width = 640;
    private int height = 360;
    private final ViewCameraLock lock;
    private final ViewNavigator navigator = new ViewNavigator();
    /** Whether it is orthographic. */
    private boolean flat;
    /** Where the view was when Shift started to move it down, which it does before a pan too. */
    private Vector3d beforeDescent;

    public static UIFreeCameraPanel getNavigationOwner(UIContext context)
    {
        if (context.menu instanceof UIDashboard dashboard && !dashboard.orbit.isDragging()
            && dashboard.getPanels().panel instanceof UIFilmPanel film
            && film.getFreeViews() != null)
        {
            return film.getFreeViews().getNavigated(context);
        }

        return null;
    }

    public UIFreeCameraPanel(UIFilmPanel film)
    {
        this.film = film;
        this.interaction = new FreeViewInteraction(film, this.viewport);
        this.lock = new ViewCameraLock(film);

        PreparedFilmScene prepared = new PreparedFilmScene(film);

        this.scene = context ->
        {
            prepared.render(context);

            if (!BBSRendering.isIrisShadowPass())
            {
                this.interaction.capture(context, this.view.pose, this.view.width, this.view.height);
            }
        };
        this.navigation.setControl(true);
        this.navigation.setViewport(() -> this.viewport);
        this.enabled = new UIToggle(UIKeys.FILM_FREE_VIEW_ENABLE, toggle -> this.setActive(toggle.getValue()));
        this.enabled.tooltip(UIKeys.FILM_FREE_VIEW_HELP);

        UIIcon reset = new UIIcon(Icons.REFRESH, button -> this.resetCamera());

        reset.tooltip(UIKeys.FILM_FREE_VIEW_RESET);

        UIIcon quality = new UIIcon(Icons.GEAR, button -> this.getContext().replaceContextMenu(menu ->
        {
            menu.action(Icons.VIDEO_CAMERA, UIKeys.FILM_FREE_VIEW_QUALITY_LOW, BBSSettings.editorFreeViewSize.get() == 640, () -> BBSSettings.editorFreeViewSize.set(640));
            menu.action(Icons.VIDEO_CAMERA, UIKeys.FILM_FREE_VIEW_QUALITY_HIGH, BBSSettings.editorFreeViewSize.get() == 1280, () -> BBSSettings.editorFreeViewSize.set(1280));
            menu.action(Icons.PLAY, UIKeys.FILM_FREE_VIEW_REFRESH_LOW, BBSSettings.editorFreeViewFps.get() == 15, () -> BBSSettings.editorFreeViewFps.set(15));
            menu.action(Icons.PLAY, UIKeys.FILM_FREE_VIEW_REFRESH_HIGH, BBSSettings.editorFreeViewFps.get() == 30, () -> BBSSettings.editorFreeViewFps.set(30));
            menu.action(Icons.PLAY, UIKeys.FILM_FREE_VIEW_REFRESH_60, BBSSettings.editorFreeViewFps.get() == 60, () -> BBSSettings.editorFreeViewFps.set(60));
            menu.action(Icons.CAMERA, UIKeys.FILM_FREE_VIEW_SHOW_CAMERA, BBSSettings.editorShowBlueCamera.get(),
                () -> BBSSettings.editorShowBlueCamera.toggle());
        }));

        quality.tooltip(UIKeys.FILM_FREE_VIEW_TITLE);

        UIIcon align = new UIIcon(Icons.FRUSTUM, button ->
        {
            if (this.isActive() && !this.film.isRunning())
            {
                this.film.getCameraRig().alignTo(this.getPosition().copy());
            }
        });

        align.tooltip(UIKeys.FILM_CAMERA_ALIGN);

        UIIcon flat = new UIIcon(Icons.BLOCK, button -> this.toggleFlat())
        {
            @Override
            public void render(UIContext context)
            {
                this.active(UIFreeCameraPanel.this.isFlat());
                super.render(context);
            }
        };

        flat.tooltip(UIKeys.FILM_VIEW_ORTHOGRAPHIC);

        UIIcon saved = new UIIcon(Icons.BOOKMARK, button -> this.getContext().replaceContextMenu(menu ->
            SavedViews.fill(menu, this.getContext(), this.film, this::getPosition, this::goTo)));

        saved.tooltip(UIKeys.FILM_VIEW_SAVED);

        UIElement toolbar = FreeViewToolbar.create(this, this.enabled, reset, align, this.lock.createButton(), flat, saved, quality);

        this.add(toolbar);

        IKey category = UIKeys.FILM_FREE_VIEW_TITLE;

        ViewKeybinds.register(this.keys(), category, true, this::isActive, (side) ->
        {
            /* The view leaves the camera, it doesn't turn it */
            this.lock.unlock();
            this.navigator.look(this.navigation.orbit, side);
        }, this::frameSelected);
        ViewKeybinds.setup(this.keys().register(Keys.VIEW_ORTHOGRAPHIC, this::toggleFlat), category, true, this::isActive);
        ViewKeybinds.setup(this.keys().register(Keys.VIEW_CAMERA, this::resetCamera), category, true, this::isActive);
    }

    public SecondarySceneView getView()
    {
        return this.view;
    }

    public Position getPosition()
    {
        this.navigation.orbit.apply(this.pose);

        return this.pose;
    }

    private void goTo(Position position)
    {
        this.lock.unlock();
        this.setPosition(position);
    }

    /** Through the camera of the film the view is always the one of its lens. */
    private boolean isFlat()
    {
        return this.flat && !this.lock.isEnabled();
    }

    private void toggleFlat()
    {
        this.flat = !this.isFlat();
        this.lock.unlock();
    }

    private boolean hasPassepartout()
    {
        return this.lock.isEnabled() && BBSSettings.editorPassepartoutOpacity.get() > 0F;
    }

    /** What is drawn: flat, or with what is around the picture when it goes through the camera. */
    private Position getShownPosition()
    {
        Position position = this.getPosition();

        this.view.near = FlatView.NEAR;

        if (this.isFlat())
        {
            Position flat = position.copy();

            /* Farther than half of what is loaded, the fog and the missing chunks would show */
            this.view.near = FlatView.apply(flat, this.navigator.getDistance(), MinecraftClient.getInstance().options.getViewDistance().getValue() * 8F);

            return flat;
        }

        if (!this.hasPassepartout())
        {
            return position;
        }

        Position wide = position.copy();

        wide.angle.fov = CameraLens.widen(position.angle.fov, PASSEPARTOUT);

        return wide;
    }

    public void setPosition(Position pose)
    {
        Position copy = new Position();

        copy.set(pose);
        this.navigation.orbit.from(copy);
    }

    public Area getViewport()
    {
        return new Area(this.viewport);
    }

    public void renderMarker(SceneContext context)
    {
        if (BBSSettings.editorShowBlueCamera.get() && this.enabled.getValue() && this.view != null && this.view.getStatus() == SecondarySceneView.Status.READY
            && !SecondarySceneRenderer.get().isRendering() && !BBSRendering.isIrisShadowPass()
            && !BBSModClient.getVideoRecorder().isRecording() && !this.film.recorder.isRecording())
        {
            FreeCameraMarker.render(context, this.getPosition(), (float) this.width / this.height);
        }
    }

    public boolean isActive()
    {
        return this.enabled.getValue();
    }

    /** Whether the mouse is over the view, so what acts on a view acts on this one. */
    public boolean isHovered()
    {
        UIContext context = this.getContext();

        return this.isActive() && context != null && this.viewport.isInside(context);
    }

    private void renderFilmCameraMarker(SceneContext context)
    {
        this.interaction.drawHands();

        if (!BBSModClient.getVideoRecorder().isRecording() && !this.film.recorder.isRecording())
        {
            this.film.getCameraRig().renderMarker(context);
        }
    }

    public void setActive(boolean enabled)
    {
        this.enabled.setValue(enabled);
        this.navigation.orbit.reset();

        if (!enabled)
        {
            this.close();

            return;
        }

        if (this.view == null || this.view.getStatus() == SecondarySceneView.Status.CLOSED)
        {
            this.view = SecondarySceneRenderer.get().openSecondaryView();
            this.resetCamera();
        }
    }

    public void resetCamera()
    {
        if (this.film.getData() != null)
        {
            this.navigation.orbit.from(this.film.getRunner().getPosition());
            this.navigation.orbit.reset();
        }
    }

    /** The picture has the shape of the video, and the quality is the size of its longest side. */
    private void updateSize()
    {
        int size = BBSSettings.editorFreeViewSize.get();
        float aspect = (float) BBSRendering.getVideoWidth() / BBSRendering.getVideoHeight();

        this.width = aspect >= 1F ? size : Math.max(1, Math.round(size * aspect));
        this.height = aspect >= 1F ? Math.max(1, Math.round(size / aspect)) : size;
    }

    private void frameSelected()
    {
        ViewTarget target = ViewTarget.find(this.film);

        if (target != null)
        {
            this.navigator.frame(this.navigation.orbit, target.point(), target.radius(), (float) this.width / this.height);
        }
    }

    /** The middle button moves around, and with Alt it changes the lens: the FOV, or the roll with Ctrl too. */
    private void startMiddleDrag(UIContext context)
    {
        Vector3i velocity = this.navigation.orbit.getVelocityPosition();

        if (Window.isShiftPressed() && this.beforeDescent != null && velocity.equals(0, -1, 0))
        {
            this.navigation.orbit.position.set(this.beforeDescent);
        }

        this.navigation.orbit.reset();

        if (Window.isAltPressed())
        {
            this.navigation.orbit.start(Window.isCtrlPressed() ? 1 : 2, context.mouseX, context.mouseY);
        }
        else
        {
            this.navigator.start(context.mouseX, context.mouseY);
        }
    }

    private void navigate(UIContext context)
    {
        boolean moving = this.navigation.orbit.isMoving() || this.navigator.isMoving();
        Position place = this.lock.follow(moving);

        if (place != null)
        {
            this.setPosition(place);
        }

        this.navigation.render(context);
        this.navigator.drag(this.navigation.orbit, context.mouseX, context.mouseY, this.hasPassepartout() ? Math.round(this.viewport.h / PASSEPARTOUT) : this.viewport.h);
        this.navigation.orbit.fov = MathUtils.clamp(this.navigation.orbit.fov, MIN_FOV, MAX_FOV);

        if (moving)
        {
            this.lock.move(this.getPosition());
        }
    }

    public boolean capturesNavigation(UIContext context)
    {
        boolean ownsMenu = context.menu == this.film.dashboard
            || context.menu instanceof DetachedPanelMenu menu && menu.getPanel() == this;

        return ownsMenu && this.enabled.getValue() && this.getContext() == context && this.viewport.isInside(context);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.enabled.getValue() || !this.viewport.isInside(context))
        {
            return false;
        }

        if (context.mouseButton == 1)
        {
            this.navigation.orbit.start(0, context.mouseX, context.mouseY);

            return true;
        }

        if (context.mouseButton == 2)
        {
            this.startMiddleDrag(context);

            return true;
        }

        return this.view != null && this.view.getStatus() == SecondarySceneView.Status.READY
            && this.interaction.mouseClicked(context);
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.navigation.mouseReleased(context);
        this.navigator.stop();
        this.interaction.mouseReleased(context);

        return false;
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (this.interaction.mouseScrolled(context))
        {
            return true;
        }

        if (!this.enabled.getValue() || !this.viewport.isInside(context))
        {
            return false;
        }

        if (this.navigation.orbit.isMoving())
        {
            /* Like in flight, the wheel is the speed while moving */
            this.navigation.mouseScrolled(context);
        }
        else
        {
            this.navigator.scroll(this.navigation.orbit, (float) context.mouseWheel);
        }

        return true;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.interaction.keyPressed(context))
        {
            return true;
        }

        if (this.capturesNavigation(context))
        {
            if (this.navigator.isDragging())
            {
                return false;
            }

            Vector3d position = new Vector3d(this.navigation.orbit.position);
            boolean still = !this.navigation.orbit.isMoving();
            boolean changed = this.navigation.orbit.keyPressed(context);

            if (changed && still)
            {
                this.beforeDescent = position;
            }

            return changed;
        }

        this.navigation.orbit.reset();

        return false;
    }

    @Override
    public void render(UIContext context)
    {
        this.updateSize();

        int available = Math.max(1, this.area.h - FreeViewToolbar.HEIGHT);
        float scale = Math.min((float) this.area.w / this.width, (float) available / this.height);
        int w = Math.max(1, (int) (this.width * scale));
        int h = Math.max(1, (int) (this.height * scale));

        this.viewport.set(this.area.mx() - w / 2, this.area.y + (available - h) / 2, w, h);
        this.area.render(context.batcher, 0xff10141a);

        if (this.enabled.getValue() && this.film.getData() != null)
        {
            if (!this.viewport.isInside(context) && !this.navigation.orbit.isDragging() && !this.navigator.isDragging())
            {
                this.navigation.orbit.reset();
            }

            this.navigate(context);

            if (this.view == null || this.view.getStatus() == SecondarySceneView.Status.CLOSED)
            {
                this.view = SecondarySceneRenderer.get().openSecondaryView();
            }

            this.view.overlay = this::renderFilmCameraMarker;
            this.view.requestFrame(this.getShownPosition(), this.width, this.height, BBSSettings.editorFreeViewFps.get(), this.scene);
            this.renderImage(context);
            context.batcher.clip(this.viewport, context);

            if (this.hasPassepartout())
            {
                Passepartout.renderFrame(context.batcher, this.viewport, 1F / PASSEPARTOUT);
            }

            if (this.view.getStatus() == SecondarySceneView.Status.READY && this.view.getLastImage() != null
                && !this.navigation.orbit.isDragging() && !this.navigator.isDragging())
            {
                this.interaction.render(context);
            }

            context.batcher.unclip(context);
        }
        else
        {
            this.renderMessage(context, UIKeys.FILM_FREE_VIEW_DISABLED);
        }

        int transportY = this.area.ey() - FreeViewToolbar.HEIGHT;

        context.batcher.box(this.area.x, transportY, this.area.ex(), this.area.ey(), 0xff10151e);
        context.batcher.box(this.area.x, transportY, this.area.ex(), transportY + 1, 0xff202731);
        context.batcher.clip(this.area, context);
        super.render(context);
        context.batcher.unclip(context);
    }

    private void renderImage(UIContext context)
    {
        Framebuffer image = this.view.getLastImage();

        if (image != null)
        {
            float scale = Math.min((float) this.viewport.w / image.textureWidth, (float) this.viewport.h / image.textureHeight);
            int w = (int) (image.textureWidth * scale);
            int h = (int) (image.textureHeight * scale);

            WindowUiRenderer.image(context, image,
                this.viewport.mx() - w / 2, this.viewport.my() - h / 2, w, h);
        }
        else
        {
            IKey message = switch (this.view.getStatus())
            {
                case RECORDING_SUSPENDED -> UIKeys.FILM_FREE_VIEW_RECORDING;
                case FAILED -> UIKeys.FILM_FREE_VIEW_FAILED;
                default -> UIKeys.FILM_FREE_VIEW_WAITING;
            };

            this.renderMessage(context, message);
        }
    }

    private void renderMessage(UIContext context, IKey message)
    {
        context.batcher.clip(this.viewport, context);

        int y = this.viewport.y + 8;

        for (String line : context.batcher.getFont().wrap(message.get(), Math.max(1, this.viewport.w - 16)))
        {
            if (y + context.batcher.getFont().getHeight() > this.viewport.ey() - 4)
            {
                break;
            }

            context.batcher.text(line, this.viewport.x + 8, y, Colors.WHITE);
            y += context.batcher.getFont().getHeight() + 3;
        }

        context.batcher.unclip(context);
    }

    @Override
    public void close()
    {
        this.navigation.orbit.reset();
        this.navigation.orbit.release();
        this.navigator.stop();
        this.lock.release();
        this.interaction.close();

        if (this.view != null)
        {
            this.view.close();
            this.view = null;
        }
    }
}
