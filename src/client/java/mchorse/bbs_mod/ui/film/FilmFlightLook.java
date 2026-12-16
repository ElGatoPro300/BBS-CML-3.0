package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.mixin.client.MouseAccessor;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;
import mchorse.bbs_mod.utils.input.MouseLookTracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import org.lwjgl.sdl.SDLMouse;

/** Owns free-flight mouse capture, independently of actor puppeteering. */
public class FilmFlightLook
{
    private final UIFilmPanel panel;
    private final MouseLookTracker look = new MouseLookTracker();
    private boolean captured;

    public FilmFlightLook(UIFilmPanel panel)
    {
        this.panel = panel;
    }

    private boolean canCapture()
    {
        UIContext context = this.panel.getContext();
        Minecraft client = Minecraft.getInstance();
        DetachedWindow window = BBSModClient.getWindows().getPreview(this.panel);
        UIBaseMenu currentMenu = window != null && window.getMenu().isPreview() && window.getMenu().getFilm() == this.panel
            ? this.panel.dashboard
            : UIScreen.getCurrentMenu();
        boolean focused = window == null ? client.isWindowActive() : window.isFocused();

        return BBSSettings.editorFlightFreeLook.get() && this.panel.isFlying()
            && !this.panel.getController().isControlling() && !this.panel.recorder.isRecording()
            && currentMenu == this.panel.dashboard
            && this.panel.dashboard.getPanels().panel == this.panel
            && focused && !client.isPaused()
            && context != null && !context.isFocused() && !UIOverlay.has(context) && !context.hasContextMenu();
    }

    public boolean isCapturing()
    {
        DetachedWindow window = BBSModClient.getWindows().getPreview(this.panel);

        if (window == null)
        {
            return this.captured && this.canCapture();
        }

        try (DetachedWindowManager.Scope scope = BBSModClient.getWindows().scope(window, false))
        {
            return this.captured && this.canCapture();
        }
    }

    /** Used for a direct hand-off when actor control ends; never flashes a visible cursor. */
    public boolean captureIfAvailable()
    {
        DetachedWindow window = BBSModClient.getWindows().getPreview(this.panel);

        if (window == null)
        {
            return this.captureIfAvailableInternal();
        }

        try (DetachedWindowManager.Scope scope = BBSModClient.getWindows().scope(window, false))
        {
            return this.captureIfAvailableInternal();
        }
    }

    private boolean captureIfAvailableInternal()
    {
        if (this.panel.getController().isControlling())
        {
            this.yieldToActor();
            return false;
        }

        if (!this.canCapture())
        {
            this.release();
            return false;
        }

        if (!this.captured || !SDLMouse.SDL_GetWindowRelativeMouseMode(Window.getWindow()))
        {
            this.clearMovement();
            Window.setCursorCaptured(true);
            this.look.reset();
            this.captured = true;
        }

        return true;
    }

    public void yieldToActor()
    {
        if (this.captured)
        {
            this.clearMovement();
        }

        this.captured = false;
        this.look.reset();
    }

    public void release()
    {
        DetachedWindow window = BBSModClient.getWindows().getPreview(this.panel);

        if (window == null)
        {
            this.releaseInternal();
            return;
        }

        try (DetachedWindowManager.Scope scope = BBSModClient.getWindows().scope(window, false))
        {
            this.releaseInternal();
        }
    }

    private void releaseInternal()
    {
        if (this.captured)
        {
            Window.setCursorCaptured(false);
            this.clearMovement();
        }

        this.captured = false;
        this.look.reset();
    }

    private void clearMovement()
    {
        this.panel.dashboard.orbit.release();
        this.panel.dashboard.orbit.reset();
        this.panel.getController().orbit.clearMovement();
    }

    public void update()
    {
        DetachedWindow window = BBSModClient.getWindows().getPreview(this.panel);

        if (window == null)
        {
            this.updateInternal();
            return;
        }

        try (DetachedWindowManager.Scope scope = BBSModClient.getWindows().scope(window, false))
        {
            this.updateInternal();
        }
    }

    private void updateInternal()
    {
        if (!this.captureIfAvailable())
        {
            return;
        }

        MouseHandler mouse = Minecraft.getInstance().mouseHandler;

        if (!this.look.sample(((MouseAccessor) mouse).bbs$getX(), ((MouseAccessor) mouse).bbs$getY()))
        {
            return;
        }

        float x = (float) this.look.getDeltaX();
        float y = (float) this.look.getDeltaY();

        if (this.panel.getController().getPovMode() == UIFilmController.CAMERA_MODE_ORBIT)
        {
            this.panel.getController().orbit.look(x, y);
        }
        else
        {
            float speed = this.panel.dashboard.orbit.getAngleSpeed();

            this.panel.dashboard.orbit.rotation.x += y * speed;
            this.panel.dashboard.orbit.rotation.y += x * speed;
        }
    }

    public boolean escape()
    {
        if (!this.isCapturing())
        {
            return false;
        }

        this.panel.setFlight(false);
        return true;
    }
}
