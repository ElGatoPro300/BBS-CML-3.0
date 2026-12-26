package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.views.SavedViews;
import mchorse.bbs_mod.ui.film.views.ViewNavigator;
import mchorse.bbs_mod.ui.film.views.ViewTarget;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;

import java.util.function.Consumer;

/**
 * Orbit, pan and zoom in the main view without flying. It moves the free view, so doing it while looking through
 * the camera leaves the camera where it is and goes on from there.
 */
public final class MainViewNavigation
{
    private final UIFilmPanel panel;
    private final ViewNavigator navigator = new ViewNavigator();

    /** Where the free view was when it was switched to the camera. */
    private Position free;

    public MainViewNavigation(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    public boolean isAvailable()
    {
        int mode = this.panel.getController().getPovMode();

        return this.panel.getData() != null && !this.panel.recorder.isRecording() && !this.panel.getController().isControlling()
            && Gizmo.INSTANCE.getTrackedGesture() == null
            && (mode == UIFilmController.CAMERA_MODE_FREE || mode == UIFilmController.CAMERA_MODE_CAMERA && !this.panel.isFlying());
    }

    public boolean mouseClicked(UIContext context)
    {
        if (context.mouseButton != 2 || this.panel.isFlying() || !this.isAvailable())
        {
            return false;
        }

        this.navigator.start(context.mouseX, context.mouseY);

        return true;
    }

    public void mouseReleased(UIContext context)
    {
        if (context.mouseButton == 2)
        {
            this.navigator.stop();
        }
    }

    public boolean mouseScrolled(UIContext context)
    {
        /* Through the camera the wheel would lose the shot by accident */
        if (this.panel.isFlying() || !this.isAvailable() || this.panel.getController().getPovMode() != UIFilmController.CAMERA_MODE_FREE)
        {
            return false;
        }

        this.move((camera) -> this.navigator.scroll(camera, (float) context.mouseWheel));

        return true;
    }

    /** Follows the mouse, which should be called every frame. */
    public void update(UIContext context, Area area)
    {
        if (!this.navigator.isDragging())
        {
            return;
        }

        if (this.panel.isFlying() || !this.isAvailable())
        {
            this.navigator.stop();
        }
        else if (this.navigator.hasDragged(context.mouseX, context.mouseY))
        {
            this.move((camera) -> this.navigator.drag(camera, context.mouseX, context.mouseY, area.h));
        }
    }

    public void look(ViewNavigator.Side side)
    {
        this.move((camera) -> this.navigator.look(camera, side));
    }

    public void frameSelected()
    {
        ViewTarget target = ViewTarget.find(this.panel);

        if (target != null)
        {
            this.move((camera) -> this.navigator.frame(camera, target.point(), target.radius(), (float) BBSRendering.getVideoWidth() / BBSRendering.getVideoHeight()));
        }
    }

    /** The places to look from that were saved with the film. */
    public void fillSavedViews(ContextMenuManager menu)
    {
        SavedViews.fill(menu, this.panel.getContext(), this.panel, () -> new Position(this.panel.getWorldCamera()), (position) -> this.move((camera) -> camera.from(position)));
    }

    /** Looks through the camera, or goes back to where the free view was. */
    public void toggleCamera()
    {
        UIFilmController controller = this.panel.getController();

        if (this.panel.isFlying())
        {
            this.panel.setFlight(false);
        }

        if (controller.getPovMode() != UIFilmController.CAMERA_MODE_CAMERA)
        {
            this.free = controller.getPovMode() == UIFilmController.CAMERA_MODE_FREE ? new Position(this.panel.getWorldCamera()) : null;
            controller.setPov(UIFilmController.CAMERA_MODE_CAMERA);

            return;
        }

        controller.setPov(UIFilmController.CAMERA_MODE_FREE);

        if (this.free != null)
        {
            this.free.apply(this.panel.getWorldCamera());
        }
    }

    private void move(Consumer<OrbitCamera> change)
    {
        if (this.panel.getController().getPovMode() == UIFilmController.CAMERA_MODE_CAMERA)
        {
            this.panel.getController().setPov(UIFilmController.CAMERA_MODE_FREE);
        }

        OrbitCamera orbit = this.panel.dashboard.orbit;
        Camera camera = this.panel.getWorldCamera();
        boolean flying = this.panel.isFlying();

        if (!flying)
        {
            orbit.setup(camera);
        }

        change.accept(orbit);

        if (!flying)
        {
            /* Nothing else places the camera in the free view, it stays where it is left */
            camera.position.set(orbit.position);
            camera.rotation.set(orbit.rotation);
        }
    }
}
