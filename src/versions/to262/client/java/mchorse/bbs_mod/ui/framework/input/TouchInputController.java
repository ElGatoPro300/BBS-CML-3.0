package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.platform.GameKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.input.GamepadTargets.Target;
import mchorse.bbs_mod.ui.input.FocusFinder;
import mchorse.bbs_mod.ui.input.FocusFinder.Box;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.PinchTracker;
import mchorse.bbs_mod.ui.input.ScrollInertia;
import mchorse.bbs_mod.ui.input.TouchEvent;
import mchorse.bbs_mod.ui.input.TouchGestureTracker;
import mchorse.bbs_mod.ui.input.TouchSurface;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns what the fingers do on a menu into the clicks, drags and scrolls it understands.
 *
 * <p>With the touches of the system, the fingers have a pointer of their own and two of them zoom
 * and move. Without them there is only the left button of the mouse, which gets the same treatment
 * of a single finger.</p>
 */
public final class TouchInputController
{
    private static final int NONE = -1;
    /** How far from a control a tap still counts as on it. */
    private static final int TAP_REACH = 6;
    /** Movement of the system cursor, in window pixels, that gives the pointer back to the mouse. */
    private static final double MOUSE_THRESHOLD = 2D;

    private final TouchGestureTracker tracker = new TouchGestureTracker();
    private final PinchTracker pinch = new PinchTracker();
    private final ScrollInertia inertia = new ScrollInertia();
    private final double[] rawX = new double[1];
    private final double[] rawY = new double[1];

    private WindowsTouchHook hook;
    private boolean enabled;
    private boolean dispatching;
    private long lastFrame;
    /** The finger caught a surface that was still scrolling, which isn't a tap on what is under it. */
    private boolean caught;

    private int firstId = NONE;
    private int secondId = NONE;
    private int firstX;
    private int firstY;
    private int secondX;
    private int secondY;

    /** Mouse button that the fingers hold down, or {@link #NONE}. */
    private int held = NONE;
    private int dragX;
    private int dragY;
    private int scrollX;
    private int scrollY;
    private boolean pointing;
    private double mouseX;
    private double mouseY;

    /** @return whether the event being delivered to the menu comes from a finger that isn't the mouse */
    public boolean isPointing()
    {
        return this.dispatching && this.hook != null;
    }

    /** @return whether the click has to wait until it is known what the finger does */
    public boolean onMouseClicked(UIBaseMenu menu, int x, int y, int button)
    {
        if (!this.enabled || this.dispatching || this.hook != null)
        {
            return false;
        }

        if (button != InputCodes.MOUSE_BUTTON_LEFT)
        {
            this.tracker.release();

            return false;
        }

        this.press(menu, x, y);

        return true;
    }

    /** @return whether the release was of a finger, and so has nothing left to do */
    public boolean onMouseReleased(UIBaseMenu menu, int x, int y, int button)
    {
        if (this.dispatching || this.hook != null || button != InputCodes.MOUSE_BUTTON_LEFT || this.tracker.getState() == TouchGestureTracker.State.IDLE)
        {
            return false;
        }

        this.move(menu, x, y);
        this.release(menu, x, y);

        return true;
    }

    /** @param parked whether the menu has given the mouse to the actor or the camera */
    public void update(UIBaseMenu menu, int mouseX, int mouseY, boolean parked)
    {
        BBSModClient.getTouch().update();
        this.enabled = BBSSettings.touchMode.get() && !parked;

        if (!this.enabled)
        {
            this.cancel(menu);

            return;
        }

        DetachedWindow window = BBSModClient.getWindows().getActive();
        long handle = window == null ? GameKeys.window() : window.getHandle();
        long now = System.currentTimeMillis();
        float delta = Math.min(0.1F, (now - this.lastFrame) / 1000F);

        this.lastFrame = now;
        this.hook = BBSModClient.getTouch().get(handle);

        if (this.hook != null)
        {
            this.returnToMouse(menu, handle);

            WindowsTouchHook hook = this.hook;

            for (TouchEvent event = hook.poll(); event != null; event = hook.poll())
            {
                this.handle(menu, window, event);

                /* The touch closed the menu, which has already let go of everything */
                if (this.hook != hook)
                {
                    return;
                }
            }

            if (this.pinch.getMode() != PinchTracker.Mode.IDLE)
            {
                this.updatePinch(menu);
            }
            else if (this.firstId != NONE)
            {
                this.move(menu, this.firstX, this.firstY);
            }
        }
        else
        {
            this.move(menu, mouseX, mouseY);
        }

        this.scroll(menu, delta);
    }

    /** Lets go of everything, for when the menu stops receiving input. */
    public void cancel(UIBaseMenu menu)
    {
        this.tracker.release();
        this.pinch.stop();
        this.inertia.stop();
        this.letGo(menu, menu.context.mouseX, menu.context.mouseY);
        this.firstId = this.secondId = NONE;

        if (this.pointing)
        {
            this.pointing = false;
            BBSModClient.getGamepad().getPointer().clear(menu);
        }

        if (this.hook != null)
        {
            this.hook.pause();
            this.hook = null;
        }
    }

    public void render(UIBaseMenu menu)
    {
        float progress = this.tracker.getLongPressProgress(System.currentTimeMillis());

        if (progress <= 0F)
        {
            return;
        }

        int w = 22;
        int h = 4;
        int x = this.tracker.getStartX() - w / 2;
        int y = this.tracker.getStartY() - 16;
        int fillW = Math.max(1, Math.round(w * progress));

        menu.context.batcher.box(x, y, x + w, y + h, BBSSettings.surfaceDark());
        menu.context.batcher.box(x, y, x + fillW, y + h, BBSSettings.primaryColor(Colors.A100));
        menu.context.batcher.outline(x, y, x + w, y + h, BBSSettings.surfaceOutline());
    }

    /* Fingers */

    private void handle(UIBaseMenu menu, DetachedWindow window, TouchEvent event)
    {
        int width = window == null ? Minecraft.getInstance().getWindow().getScreenWidth() : window.getNativeWidth();
        int height = window == null ? Minecraft.getInstance().getWindow().getScreenHeight() : window.getNativeHeight();
        int x = event.x() * menu.width / Math.max(1, width);
        int y = event.y() * menu.height / Math.max(1, height);
        boolean first = event.id() == this.firstId;

        if (event.phase() == TouchEvent.Phase.DOWN)
        {
            this.addFinger(menu, window, event.id(), x, y);

            return;
        }

        if (!first && event.id() != this.secondId)
        {
            return;
        }

        if (event.phase() != TouchEvent.Phase.CANCEL)
        {
            this.firstX = first ? x : this.firstX;
            this.firstY = first ? y : this.firstY;
            this.secondX = first ? this.secondX : x;
            this.secondY = first ? this.secondY : y;
        }

        if (event.phase() != TouchEvent.Phase.MOVE)
        {
            this.removeFinger(menu, event.phase() == TouchEvent.Phase.CANCEL);
        }
    }

    private void addFinger(UIBaseMenu menu, DetachedWindow window, int id, int x, int y)
    {
        if (this.firstId == NONE)
        {
            this.firstId = id;
            this.firstX = x;
            this.firstY = y;
            this.point(menu, window, x, y);
            this.press(menu, x, y);
        }
        else if (this.secondId == NONE)
        {
            /* The first finger may have already started something, which ends here */
            this.tracker.release();
            this.letGo(menu, this.firstX, this.firstY);
            this.secondId = id;
            this.secondX = x;
            this.secondY = y;
            this.pinch.start(this.firstX, this.firstY, x, y);
        }
    }

    private void removeFinger(UIBaseMenu menu, boolean canceled)
    {
        if (this.pinch.getMode() != PinchTracker.Mode.IDLE)
        {
            this.pinch.stop();
            this.letGo(menu, this.pinch.getX(), this.pinch.getY());
        }
        else if (canceled)
        {
            this.tracker.release();
            this.letGo(menu, this.firstX, this.firstY);
        }
        else
        {
            this.move(menu, this.firstX, this.firstY);
            this.release(menu, this.firstX, this.firstY);
        }

        /* The finger that stays does nothing until it is lifted and comes down again */
        this.firstId = this.secondId = NONE;
    }

    private void updatePinch(UIBaseMenu menu)
    {
        int lastX = this.pinch.getX();
        int lastY = this.pinch.getY();
        boolean decided = this.pinch.update(this.firstX, this.firstY, this.secondX, this.secondY);
        int x = this.pinch.getX();
        int y = this.pinch.getY();

        if (this.pinch.getMode() == PinchTracker.Mode.ZOOM)
        {
            /* The wheel scrolls these instead of zooming them */
            int notches = this.isScrollable() ? 0 : this.pinch.consumeNotches();

            for (int i = 0; i < Math.abs(notches); i++)
            {
                this.dispatch(() -> menu.mouseScrolled(this.pinch.getStartX(), this.pinch.getStartY(), 0D, Integer.signum(notches)));
            }
        }
        else if (this.pinch.getMode() == PinchTracker.Mode.PAN)
        {
            if (this.isScrollable())
            {
                this.dispatch(() -> menu.mouseDragScrolled(this.pinch.getStartX(), this.pinch.getStartY(), x - lastX, y - lastY));

                return;
            }

            if (decided)
            {
                this.hold(menu, this.pinch.getStartX(), this.pinch.getStartY(), InputCodes.MOUSE_BUTTON_MIDDLE);
            }

            this.dragPointer(menu, x, y);
        }
    }

    private boolean isScrollable()
    {
        return this.tracker.getSurface() == TouchSurface.SCROLL || this.tracker.getSurface() == TouchSurface.SCROLL_VERTICAL;
    }

    /* Gestures of one finger, or of the mouse in its place */

    private void press(UIBaseMenu menu, int x, int y)
    {
        this.caught = this.inertia.isActive();
        this.inertia.stop();
        this.tracker.press(x, y, System.currentTimeMillis(), TouchSurfaces.find(menu, x, y));
    }

    private void move(UIBaseMenu menu, int x, int y)
    {
        boolean changed = this.tracker.update(x, y, System.currentTimeMillis());
        int startX = this.tracker.getStartX();
        int startY = this.tracker.getStartY();

        if (changed && this.tracker.getState() == TouchGestureTracker.State.LONG_PRESSED)
        {
            this.click(menu, startX, startY, InputCodes.MOUSE_BUTTON_RIGHT);
        }
        else if (changed && this.tracker.getState() == TouchGestureTracker.State.DRAGGING)
        {
            this.hold(menu, startX, startY, InputCodes.MOUSE_BUTTON_LEFT);
        }

        if (this.tracker.getState() == TouchGestureTracker.State.DRAGGING)
        {
            this.dragPointer(menu, x, y);
        }
    }

    private void release(UIBaseMenu menu, int x, int y)
    {
        TouchGestureTracker.State state = this.tracker.release();

        if (state == TouchGestureTracker.State.HOLDING && !this.caught)
        {
            this.tap(menu, this.tracker.getStartX(), this.tracker.getStartY());
        }
        else if (state == TouchGestureTracker.State.SCROLLING)
        {
            this.inertia.start();
        }

        this.letGo(menu, x, y);
    }

    private void tap(UIBaseMenu menu, int x, int y)
    {
        TouchSurface surface = this.tracker.getSurface();

        if (surface != TouchSurface.CONTROL && GamepadContexts.find(menu, x, y, false) != GamepadContext.TIMELINE)
        {
            List<Box> boxes = new ArrayList<>();

            for (Target target : GamepadTargets.collect(menu))
            {
                if (target.visible())
                {
                    boxes.add(target.box());
                }
            }

            int near = FocusFinder.findNear(boxes, x, y, TAP_REACH);

            if (near >= 0)
            {
                x = boxes.get(near).clampX(x);
                y = boxes.get(near).clampY(y);
            }
        }

        this.setPointer(menu, x, y);
        this.click(menu, x, y, InputCodes.MOUSE_BUTTON_LEFT);
    }

    /** Scrolls the surface with the finger, or on its own after it. */
    private void scroll(UIBaseMenu menu, float delta)
    {
        int dx = 0;
        int dy = 0;

        if (this.tracker.getState() == TouchGestureTracker.State.SCROLLING)
        {
            dx = this.tracker.consumeScrollX();
            dy = this.tracker.consumeScrollY();
            /* Where the finger started, so the surface keeps following it out of its bounds */
            this.scrollX = this.tracker.getStartX();
            this.scrollY = this.tracker.getStartY();
            this.inertia.track(dx, dy, delta);
        }
        else if (this.inertia.isActive())
        {
            this.inertia.update(delta);
            dx = this.inertia.consumeX();
            dy = this.inertia.consumeY();
        }

        if (dx != 0 || dy != 0)
        {
            int x = dx;
            int y = dy;

            this.dispatch(() -> menu.mouseDragScrolled(this.scrollX, this.scrollY, x, y));
        }
    }

    /* Mouse */

    private void click(UIBaseMenu menu, int x, int y, int button)
    {
        this.hold(menu, x, y, button);
        this.letGo(menu, x, y);
    }

    private void hold(UIBaseMenu menu, int x, int y, int button)
    {
        this.letGo(menu, x, y);
        this.held = button;
        this.dragX = x;
        this.dragY = y;

        if (this.hook != null)
        {
            BBSModClient.getGamepad().getState().pressButton(button);
        }

        this.dispatch(() -> menu.mouseClicked(x, y, button));
    }

    private void letGo(UIBaseMenu menu, int x, int y)
    {
        int button = this.held;

        if (button == NONE)
        {
            return;
        }

        this.held = NONE;

        if (this.hook != null)
        {
            BBSModClient.getGamepad().getState().releaseButton(button);
        }

        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();
        boolean active = this.pointing && pointer.isActive(menu);

        this.dispatch(() -> menu.mouseReleased(active ? pointer.getX() : x, active ? pointer.getY() : y, button));
    }

    private void dispatch(Runnable events)
    {
        boolean previous = this.dispatching;

        this.dispatching = true;

        try
        {
            events.run();
        }
        finally
        {
            this.dispatching = previous;
        }
    }

    /* Pointer */

    private void point(UIBaseMenu menu, DetachedWindow window, int x, int y)
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        pointer.activate(menu, window, x, y);
        pointer.set(x, y);
        this.pointing = true;
    }

    private void setPointer(UIBaseMenu menu, int x, int y)
    {
        if (this.pointing && BBSModClient.getGamepad().getPointer().isActive(menu))
        {
            BBSModClient.getGamepad().getPointer().set(x, y);
        }
    }

    /**
     * Moves the pointer as much as the finger did, instead of to the finger: dragging a number past
     * the edge of the window takes the pointer to the other side, and it has to go on from there.
     */
    private void dragPointer(UIBaseMenu menu, int x, int y)
    {
        if (this.pointing && BBSModClient.getGamepad().getPointer().isActive(menu))
        {
            BBSModClient.getGamepad().getPointer().move(x - this.dragX, y - this.dragY);
        }

        this.dragX = x;
        this.dragY = y;
    }

    /** After a touch the pointer stays there until the mouse is moved. */
    private void returnToMouse(UIBaseMenu menu, long handle)
    {
        GLFW.glfwGetCursorPos(handle, this.rawX, this.rawY);

        boolean moved = Math.abs(this.rawX[0] - this.mouseX) > MOUSE_THRESHOLD || Math.abs(this.rawY[0] - this.mouseY) > MOUSE_THRESHOLD;

        if (!moved)
        {
            return;
        }

        this.mouseX = this.rawX[0];
        this.mouseY = this.rawY[0];

        if (this.pointing && this.firstId == NONE)
        {
            this.pointing = false;
            BBSModClient.getGamepad().getPointer().clear(menu);
        }
    }
}
