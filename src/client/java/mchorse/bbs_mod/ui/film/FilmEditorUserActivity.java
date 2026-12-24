package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.input.GamepadSettings;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.Vec3d;

import org.joml.Vector3d;

import org.lwjgl.glfw.GLFW;

/**
 * Tracks whether the user is actively editing (not AFK) for the film's {@code time_spent_active} counter.
 * AFK = no keyboard/mouse input for {@link #AFK_IDLE_MS} while the game window is focused.
 *
 * <p>Also owns the one-shot post-open teleport distance warning ({@code entered}).</p>
 */
public final class FilmEditorUserActivity
{
    /**
     * Idle time after which the user is considered AFK (no time added to the active counter).
     */
    private static final long AFK_IDLE_MS = 120_000L;

    private int lastMouseX = Integer.MIN_VALUE;
    private int lastMouseY = Integer.MIN_VALUE;
    private long lastActivityMs;
    private long lastTime;
    private double timeSpentActiveAccumulator;
    private boolean entered;

    public void reset()
    {
        this.lastTime = 0L;
        this.lastMouseX = Integer.MIN_VALUE;
        this.lastMouseY = Integer.MIN_VALUE;
        this.lastActivityMs = 0L;
        this.timeSpentActiveAccumulator = 0D;
        this.entered = false;
    }

    public void onFilmOpened()
    {
        this.reset();
        this.lastMouseX = Integer.MIN_VALUE;
        this.lastMouseY = Integer.MIN_VALUE;
        this.lastActivityMs = System.currentTimeMillis();
        this.entered = true;
    }

    public void onFilmClosed()
    {
        this.reset();
    }

    /**
     * Accumulate active time into {@code film.timeSpentActive} when the user is not AFK.
     */
    public void updateActiveTime(MinecraftClient mc, UIContext context, Film film)
    {
        if (film == null)
        {
            return;
        }

        if (this.lastTime == 0)
        {
            this.lastTime = System.currentTimeMillis();
        }

        long now = System.currentTimeMillis();
        long diff = now - this.lastTime;

        this.lastTime = now;

        if (this.shouldAccumulateActiveTime(mc, context, now))
        {
            this.timeSpentActiveAccumulator += Math.max(0L, Math.min(diff, 1000L));
        }

        /* Batch updates to once per second to avoid undo history pollution
         * and reduce set() overhead; display already refreshes every 1s */
        if (this.timeSpentActiveAccumulator >= 1000)
        {
            long ticks = (long) (this.timeSpentActiveAccumulator / 50);

            String uuid = mc.player != null ? mc.player.getUuidAsString()
                : mc.getSession().getUuidOrNull() == null ? "" : mc.getSession().getUuidOrNull().toString();
            film.addWork(uuid,
                mc.getSession().getUsername(), ticks);
            this.timeSpentActiveAccumulator -= ticks * 50;
        }
    }

    /**
     * One-shot warning when the player is far from the film camera after opening a film.
     */
    public void maybeWarnFarFromCamera(UIContext context, Camera camera)
    {
        if (!this.entered)
        {
            return;
        }

        this.entered = false;

        /* With the status icons the warning stays on screen as an icon, not as a toast */
        if (!BBSSettings.editorFilmStatusIcons.get() && isFarFromScene(camera))
        {
            context.notifyError(UIKeys.FILM_TELEPORT_DESCRIPTION);
        }
    }

    /** Whether the camera is further from the player than the world is drawn. */
    public static boolean isFarFromScene(Camera camera)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity player = mc.player;

        if (player == null || camera == null)
        {
            return false;
        }

        Vec3d pos = player.getPos();
        Vector3d cameraPos = camera.position;
        double distance = cameraPos.distance(pos.x, pos.y, pos.z);

        return distance > mc.options.getViewDistance().getValue() * 12;
    }

    /**
     * @return {@code true} if the non-AFK timer should accumulate the elapsed real-time delta for this frame.
     */
    public boolean shouldAccumulateActiveTime(MinecraftClient mc, UIContext context, long nowMs)
    {
        if (!mc.isWindowFocused() || mc.isPaused())
        {
            return false;
        }

        if (this.detectActivity(mc, context))
        {
            this.lastActivityMs = nowMs;
        }

        return nowMs - this.lastActivityMs < AFK_IDLE_MS;
    }

    private boolean detectActivity(MinecraftClient mc, UIContext context)
    {
        if (context.mouseX != this.lastMouseX || context.mouseY != this.lastMouseY)
        {
            this.lastMouseX = context.mouseX;
            this.lastMouseY = context.mouseY;
            return true;
        }

        if (context.mouseWheel != 0D || context.mouseWheelHorizontal != 0D)
        {
            return true;
        }

        if (BBSModClient.getGamepad().getDevice().getSnapshot().isUsed(GamepadSettings.getDeadzone()))
        {
            return true;
        }

        long handle = mc.getWindow().getHandle();

        for (int b = 0; b <= GLFW.GLFW_MOUSE_BUTTON_LAST; b++)
        {
            if (GLFW.glfwGetMouseButton(handle, b) == GLFW.GLFW_PRESS)
            {
                return true;
            }
        }

        if (context.getKeyAction() != KeyAction.RELEASED && context.getKeyCode() != GLFW.GLFW_KEY_UNKNOWN)
        {
            return true;
        }

        for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++)
        {
            if (key != GLFW.GLFW_KEY_UNKNOWN && InputUtil.isKeyPressed(handle, key))
            {
                return true;
            }
        }

        return false;
    }
}
