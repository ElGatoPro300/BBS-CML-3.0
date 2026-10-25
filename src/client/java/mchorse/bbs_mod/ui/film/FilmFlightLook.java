package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.input.MouseLookTracker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;

import org.lwjgl.glfw.GLFW;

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
        MinecraftClient client = MinecraftClient.getInstance();

        return BBSSettings.editorFlightFreeLook.get() && this.panel.isFlying()
            && !this.panel.getController().isControlling() && !this.panel.recorder.isRecording()
            && UIScreen.getCurrentMenu() == this.panel.dashboard
            && this.panel.dashboard.getPanels().panel == this.panel
            && client.isWindowFocused() && !client.isPaused()
            && context != null && !context.isFocused() && !UIOverlay.has(context) && !context.hasContextMenu();
    }

    public boolean isCapturing()
    {
        return this.captured && this.canCapture();
    }

    /** Used for a direct hand-off when actor control ends; never flashes a visible cursor. */
    public boolean captureIfAvailable()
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

        if (!this.captured || GLFW.glfwGetInputMode(Window.getWindow(), GLFW.GLFW_CURSOR) != GLFW.GLFW_CURSOR_DISABLED)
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
        if (!this.captureIfAvailable())
        {
            return;
        }

        Mouse mouse = MinecraftClient.getInstance().mouse;

        if (!this.look.sample(mouse.getX(), mouse.getY()))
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
