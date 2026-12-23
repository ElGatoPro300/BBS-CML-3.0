package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.KeyRepeat;
import mchorse.bbs_mod.ui.input.WheelAccumulator;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;

import org.lwjgl.glfw.GLFW;

/**
 * Drives one menu with the gamepad while the window of the menu has the focus.
 *
 * <p>The controller attaches when the menu gets the gamepad and detaches when it loses it (another
 * window, another menu, the gamepad unplugged). What is held at the moment of attaching is ignored
 * until it is let go, and what it holds at the moment of detaching is released.</p>
 */
public final class GamepadInputController
{
    private static final float PRECISION_MULTIPLIER = 0.35F;
    /** Movement of the system cursor, in window pixels, that gives the cursor back to the mouse. */
    private static final double MOUSE_THRESHOLD = 2D;

    private final GamepadButton[] all = GamepadButton.values();
    private final boolean[] down = new boolean[this.all.length];
    /** What each button pressed, kept so its release matches even if the binding or the context change meanwhile. */
    private final GamepadActionDispatcher.Press[] pressed = new GamepadActionDispatcher.Press[this.all.length];
    private final KeyRepeat[] repeats = new KeyRepeat[this.all.length];
    private final WheelAccumulator wheel = new WheelAccumulator();
    private final float[] stick = new float[2];
    private final double[] rawX = new double[1];
    private final double[] rawY = new double[1];

    private boolean attached;
    private boolean dispatching;
    private double mouseX;
    private double mouseY;
    private long lastFrame;

    public GamepadInputController()
    {
        for (int i = 0; i < this.repeats.length; i++)
        {
            this.repeats[i] = new KeyRepeat();
        }
    }

    /**
     * @param parked whether the menu has given the mouse to the actor or the camera: there is no
     * cursor then, but the buttons keep working
     */
    public void poll(UIBaseMenu menu, int mouseX, int mouseY, boolean parked)
    {
        GamepadInput input = BBSModClient.getGamepad();
        DetachedWindow window = BBSModClient.getWindows().getActive();
        long handle = BBSSettings.gamepadMode.get() ? this.getFocusedHandle(window) : 0L;

        if (handle == 0L || !input.getDevice().refresh())
        {
            this.detach(menu);

            return;
        }

        GamepadSnapshot snapshot = input.getDevice().getSnapshot();

        if (!this.attached)
        {
            this.attach(snapshot, handle);

            return;
        }

        long now = System.currentTimeMillis();
        float delta = Math.min(0.05F, (now - this.lastFrame) / 1000F);

        this.lastFrame = now;

        GamepadContext context = this.getContext(menu, mouseX, mouseY);
        boolean driving = context == GamepadContext.FLIGHT || context == GamepadContext.ACTOR;

        if (driving || this.wasMouseMoved(handle))
        {
            input.getPointer().clear(menu);
        }

        input.getMotion().clear();

        if (context == GamepadContext.FLIGHT)
        {
            input.getDriver().fly(menu, snapshot, this.getAmount(snapshot, GamepadAction.FLY_UP) - this.getAmount(snapshot, GamepadAction.FLY_DOWN), delta);
        }
        else if (context == GamepadContext.ACTOR)
        {
            input.getDriver().control(GamepadContexts.getFilm(menu), snapshot, this.isHeld(GamepadAction.SPRINT), delta);
        }
        else if (!parked)
        {
            boolean precision = this.isHeld(GamepadAction.PRECISION);

            this.movePointer(menu, window, snapshot, mouseX, mouseY, delta * (precision ? PRECISION_MULTIPLIER : 1F));
            this.scroll(menu, snapshot, mouseX, mouseY, delta * (precision ? PRECISION_MULTIPLIER : 1F));
        }

        for (int i = 0; i < this.all.length && this.attached; i++)
        {
            this.handleButton(menu, window, snapshot, i, now, mouseX, mouseY);
        }
    }

    /** Lets go of everything the gamepad holds in this menu and hides its cursor. */
    public void detach(UIBaseMenu menu)
    {
        if (!this.attached)
        {
            return;
        }

        this.attached = false;

        for (int i = 0; i < this.all.length; i++)
        {
            this.release(menu, i, menu.context.mouseX, menu.context.mouseY);
        }

        BBSModClient.getGamepad().getPointer().clear(menu);
        BBSModClient.getGamepad().getDriver().rest(menu);
    }

    /** @return whether the event being delivered to the menu comes from the gamepad */
    public boolean isDispatching()
    {
        return this.dispatching;
    }

    /** A click of the real mouse happens where the real mouse is, so the cursor goes back to it. */
    public void onMouseClicked(UIBaseMenu menu)
    {
        if (!this.dispatching)
        {
            BBSModClient.getGamepad().getPointer().clear(menu);
        }
    }

    public void renderCursor(UIBaseMenu menu)
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        if (!pointer.isActive(menu))
        {
            return;
        }

        int x = pointer.getX();
        int y = pointer.getY();
        int accent = BBSSettings.primaryColor(Colors.A100);

        menu.context.batcher.box(x - 5, y - 1, x + 6, y + 2, accent);
        menu.context.batcher.box(x - 1, y - 5, x + 2, y + 6, accent);
        menu.context.batcher.box(x - 4, y, x + 5, y + 1, Colors.WHITE);
        menu.context.batcher.box(x, y - 4, x + 1, y + 5, Colors.WHITE);
    }

    private void attach(GamepadSnapshot snapshot, long handle)
    {
        this.attached = true;
        this.lastFrame = System.currentTimeMillis();
        this.wheel.reset();

        for (int i = 0; i < this.all.length; i++)
        {
            this.down[i] = snapshot.isDown(this.all[i]);
        }

        GLFW.glfwGetCursorPos(handle, this.rawX, this.rawY);

        this.mouseX = this.rawX[0];
        this.mouseY = this.rawY[0];
    }

    /**
     * The main menu is rendered with no active window even while a detached one has the focus, so it
     * has to check that none has it.
     */
    private long getFocusedHandle(DetachedWindow window)
    {
        if (window != null)
        {
            return window.isFocused() ? window.getHandle() : 0L;
        }

        long main = MinecraftClient.getInstance().getWindow().getHandle();

        return BBSModClient.getWindows().inputHandle() == 0L && GLFW.glfwGetWindowAttrib(main, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE ? main : 0L;
    }

    private boolean wasMouseMoved(long handle)
    {
        GLFW.glfwGetCursorPos(handle, this.rawX, this.rawY);

        if (Math.abs(this.rawX[0] - this.mouseX) <= MOUSE_THRESHOLD && Math.abs(this.rawY[0] - this.mouseY) <= MOUSE_THRESHOLD)
        {
            return false;
        }

        this.mouseX = this.rawX[0];
        this.mouseY = this.rawY[0];

        return true;
    }

    private void movePointer(UIBaseMenu menu, DetachedWindow window, GamepadSnapshot snapshot, int mouseX, int mouseY, float delta)
    {
        GamepadInputMath.shapeStick(snapshot.leftX, snapshot.leftY, GamepadSettings.getDeadzone(), this.stick);

        if (this.stick[0] == 0F && this.stick[1] == 0F)
        {
            return;
        }

        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();
        float speed = GamepadSettings.getCursorSpeed() * delta;

        pointer.activate(menu, window, mouseX, mouseY);
        pointer.move(this.stick[0] * speed, this.stick[1] * speed);
    }

    private void scroll(UIBaseMenu menu, GamepadSnapshot snapshot, int mouseX, int mouseY, float delta)
    {
        GamepadInputMath.shapeStick(snapshot.rightX, snapshot.rightY, GamepadSettings.getDeadzone(), this.stick);

        if (this.stick[0] == 0F && this.stick[1] == 0F)
        {
            this.wheel.reset();

            return;
        }

        float speed = GamepadSettings.getScrollSpeed() * delta;

        this.wheel.add(-this.stick[0] * speed, -this.stick[1] * speed);

        int x = this.wheel.consumeX();
        int y = this.wheel.consumeY();
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();
        boolean active = pointer.isActive(menu);

        for (int i = 0, c = Math.max(Math.abs(x), Math.abs(y)); i < c; i++)
        {
            menu.mouseScrolled(active ? pointer.getX() : mouseX, active ? pointer.getY() : mouseY, Integer.signum(x), Integer.signum(y));
        }
    }

    private void handleButton(UIBaseMenu menu, DetachedWindow window, GamepadSnapshot snapshot, int index, long now, int mouseX, int mouseY)
    {
        boolean isDown = snapshot.isDown(this.all[index]);
        boolean wasDown = this.down[index];
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        this.down[index] = isDown;

        if (isDown && !wasDown)
        {
            GamepadContext context = this.getContext(menu, mouseX, mouseY);

            if (context == GamepadContext.INTERFACE || context == GamepadContext.TIMELINE)
            {
                pointer.activate(menu, window, mouseX, mouseY);
            }

            if (context == GamepadContext.ACTOR && BBSModClient.getGamepad().getDriver().isRecorded(menu, this.all[index]))
            {
                return;
            }

            int x = this.getX(menu, mouseX);
            int y = this.getY(menu, mouseY);
            GamepadBinding binding = GamepadSettings.getBinding(context, this.all[index], this.isHeld(GamepadAction.MODIFIER));

            this.repeats[index].start(now);
            this.dispatch(() -> this.press(menu, index, binding, x, y));

            BBSModClient.getGamepad().getDriver().act(menu, binding);
        }
        else if (isDown && this.pressed[index] != null && this.repeats[index].poll(now))
        {
            this.dispatch(() -> this.getDispatcher().repeat(menu, this.pressed[index], this.getX(menu, mouseX), this.getY(menu, mouseY)));
        }
        else if (!isDown)
        {
            this.release(menu, index, this.getX(menu, mouseX), this.getY(menu, mouseY));
        }
    }

    private void press(UIBaseMenu menu, int index, GamepadBinding binding, int x, int y)
    {
        GamepadActionDispatcher.Press press = this.getDispatcher().press(menu, binding, x, y);

        if (this.attached)
        {
            this.pressed[index] = press;
        }
        else
        {
            /* The press closed the menu, which has already let go of everything else */
            this.getDispatcher().release(menu, press, x, y);
        }
    }

    private void release(UIBaseMenu menu, int index, int x, int y)
    {
        GamepadActionDispatcher.Press press = this.pressed[index];

        if (press == null)
        {
            return;
        }

        this.pressed[index] = null;
        this.repeats[index].stop();
        this.dispatch(() -> this.getDispatcher().release(menu, press, x, y));
    }

    /** Marks the events as the gamepad's own, so they aren't taken for clicks of the real mouse. */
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

    private GamepadActionDispatcher getDispatcher()
    {
        return BBSModClient.getGamepad().getDispatcher();
    }

    private GamepadContext getContext(UIBaseMenu menu, int mouseX, int mouseY)
    {
        return GamepadContexts.find(menu, this.getX(menu, mouseX), this.getY(menu, mouseY), this.isHeld(GamepadAction.FLY_CAMERA));
    }

    /** @return how much an action is pressed: the pressure of a trigger, or all of it with a button */
    private float getAmount(GamepadSnapshot snapshot, GamepadAction action)
    {
        float amount = 0F;

        for (int i = 0; i < this.all.length; i++)
        {
            if (this.pressed[i] != null && this.pressed[i].binding().is(action))
            {
                amount = Math.max(amount, switch (this.all[i])
                {
                    case LT -> snapshot.leftTrigger;
                    case RT -> snapshot.rightTrigger;
                    default -> 1F;
                });
            }
        }

        return amount;
    }

    private int getX(UIBaseMenu menu, int mouseX)
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        return pointer.isActive(menu) ? pointer.getX() : mouseX;
    }

    private int getY(UIBaseMenu menu, int mouseY)
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        return pointer.isActive(menu) ? pointer.getY() : mouseY;
    }

    private boolean isHeld(GamepadAction action)
    {
        for (GamepadActionDispatcher.Press press : this.pressed)
        {
            if (press != null && press.binding().is(action))
            {
                return true;
            }
        }

        return false;
    }
}
