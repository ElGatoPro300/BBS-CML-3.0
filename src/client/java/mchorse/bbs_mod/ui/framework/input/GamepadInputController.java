package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.GamepadStyle;
import mchorse.bbs_mod.ui.input.KeyRepeat;
import mchorse.bbs_mod.ui.input.WheelAccumulator;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;

import org.lwjgl.sdl.SDLVideo;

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
    private final GamepadNavigator navigator = new GamepadNavigator();
    private final GamepadKeyboard keyboard = new GamepadKeyboard();
    private final GamepadRadialMenu radial = new GamepadRadialMenu();
    private final float[] rawX = new float[1];
    private final float[] rawY = new float[1];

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
        /* A vibration ends even if this window has no longer the gamepad */
        input.getRumble().update(System.currentTimeMillis());

        long handle = BBSSettings.gamepadMode.get() ? this.getFocusedHandle(window) : 0L;

        if (handle == 0L || !input.getDevice().refresh())
        {
            this.detach(menu);

            return;
        }

        GamepadSnapshot snapshot = input.getDevice().getSnapshot();

        if (!this.attached)
        {
            this.attach(snapshot);

            return;
        }

        long now = System.currentTimeMillis();
        float delta = Math.min(0.05F, (now - this.lastFrame) / 1000F);

        this.lastFrame = now;
        input.getDriver().sense(input.getDevice(), this.isHeld(GamepadAction.STOP_GYRO), delta);

        if (this.keyboard.isOpen())
        {
            input.getMotion().clear();
            this.updateKeyboard(menu, snapshot, now);

            return;
        }

        GamepadContext context = this.getContext(menu, mouseX, mouseY);
        boolean driving = context == GamepadContext.FLIGHT || context == GamepadContext.ACTOR;

        if (driving || this.wasMouseMoved())
        {
            input.getPointer().clear(menu);
            this.navigator.clear();
        }

        input.getMotion().clear();

        if (this.radial.isOpen())
        {
            this.updateRadial(snapshot);
        }
        else if (context == GamepadContext.FLIGHT)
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
            this.navigator.update(menu, input.getPointer(), now);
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
        this.keyboard.close();
        this.radial.close();
        this.navigator.clear();

        for (int i = 0; i < this.all.length; i++)
        {
            this.release(menu, i, menu.context.mouseX, menu.context.mouseY);
        }

        BBSModClient.getGamepad().getPointer().clear(menu);
        BBSModClient.getGamepad().getDriver().rest(menu);
        BBSModClient.getGamepad().getRumble().stop();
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
            this.navigator.clear();
            this.keyboard.close();
        }
    }

    public void render(UIBaseMenu menu)
    {
        if (!this.attached)
        {
            return;
        }

        GamepadStyle style = BBSModClient.getGamepad().getDevice().getStyle();
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();
        boolean modifier = this.isHeld(GamepadAction.MODIFIER);

        if (this.keyboard.isOpen())
        {
            this.keyboard.render(menu, style);
        }
        else if (this.radial.isOpen())
        {
            this.radial.render(menu);
        }
        else if (modifier || GamepadSettings.isShowingHints())
        {
            GamepadHints.render(menu, style, this.getContext(menu, menu.context.mouseX, menu.context.mouseY), modifier);
        }

        if (this.radial.isOpen() || !pointer.isActive(menu))
        {
            return;
        }

        if (this.navigator.isActive())
        {
            this.navigator.render(menu);
        }
        else if (!this.keyboard.isOpen())
        {
            this.renderCursor(menu, pointer);
        }
    }

    private void renderCursor(UIBaseMenu menu, GamepadPointer pointer)
    {
        int x = pointer.getX();
        int y = pointer.getY();
        int accent = BBSSettings.primaryColor(Colors.A100);

        menu.context.batcher.box(x - 5, y - 1, x + 6, y + 2, accent);
        menu.context.batcher.box(x - 1, y - 5, x + 2, y + 6, accent);
        menu.context.batcher.box(x - 4, y, x + 5, y + 1, Colors.WHITE);
        menu.context.batcher.box(x, y - 4, x + 1, y + 5, Colors.WHITE);
    }

    private void attach(GamepadSnapshot snapshot)
    {
        this.attached = true;
        this.lastFrame = System.currentTimeMillis();
        this.wheel.reset();

        for (int i = 0; i < this.all.length; i++)
        {
            this.down[i] = snapshot.isDown(this.all[i]);
        }

        Window.readSystemCursor(this.rawX, this.rawY);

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

        long main = Minecraft.getInstance().getWindow().handle();

        return BBSModClient.getWindows().inputHandle() == 0L && (SDLVideo.SDL_GetWindowFlags(main) & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0L ? main : 0L;
    }

    private boolean wasMouseMoved()
    {
        Window.readSystemCursor(this.rawX, this.rawY);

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

        this.navigator.clear();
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
            menu.recordGamepadScroll(y != 0 ? Integer.signum(y) : Integer.signum(x));
            menu.mouseScrolled(active ? pointer.getX() : mouseX, active ? pointer.getY() : mouseY, Integer.signum(x), Integer.signum(y));
        }
    }

    private void handleButton(UIBaseMenu menu, DetachedWindow window, GamepadSnapshot snapshot, int index, long now, int mouseX, int mouseY)
    {
        boolean isDown = snapshot.isDown(this.all[index]);
        boolean wasDown = this.down[index];
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        this.down[index] = isDown;

        /* A press that opened the keyboard or the ring takes the rest of the buttons with it */
        if (isDown && (this.radial.isOpen() || this.keyboard.isOpen()))
        {
            return;
        }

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

            if (this.all[index] == GamepadButton.LT || this.all[index] == GamepadButton.RT)
            {
                BBSModClient.getGamepad().getRumble().click(this.all[index]);
            }

            menu.recordGamepadButton(this.all[index]);
            this.repeats[index].start(now);
            this.dispatch(() -> this.press(menu, index, binding, x, y));

            this.act(menu, binding, now);
        }
        else if (isDown && this.pressed[index] != null && this.repeats[index].poll(now))
        {
            this.dispatch(() -> this.getDispatcher().repeat(menu, this.pressed[index], this.getX(menu, mouseX), this.getY(menu, mouseY)));
            this.navigate(menu, this.pressed[index], now);
        }
        else if (!isDown)
        {
            this.release(menu, index, this.getX(menu, mouseX), this.getY(menu, mouseY));
        }
    }

    /** Does what an action has besides its key or mouse button. */
    private void act(UIBaseMenu menu, GamepadBinding binding, long now)
    {
        if (!this.attached)
        {
            return;
        }

        if (binding.is(GamepadAction.RADIAL_MENU))
        {
            this.radial.open();
        }
        else if (binding.shortcut() == null && binding.action().isNavigation())
        {
            this.navigator.move(menu, BBSModClient.getGamepad().getPointer(), binding.action().navigateX, binding.action().navigateY, now);
        }
        else
        {
            BBSModClient.getGamepad().getDriver().act(menu, binding);
        }
    }

    private void navigate(UIBaseMenu menu, GamepadActionDispatcher.Press press, long now)
    {
        if (press != null && press.binding().shortcut() == null && press.binding().action().isNavigation())
        {
            this.act(menu, press.binding(), now);
        }
    }

    private void updateRadial(GamepadSnapshot snapshot)
    {
        boolean right = Math.hypot(snapshot.rightX, snapshot.rightY) > Math.hypot(snapshot.leftX, snapshot.leftY);

        if (this.radial.point(right ? snapshot.rightX : snapshot.leftX, right ? snapshot.rightY : snapshot.leftY))
        {
            BBSModClient.getGamepad().getRumble().pulse(0.4F, 30L);
        }
    }

    private void updateKeyboard(UIBaseMenu menu, GamepadSnapshot snapshot, long now)
    {
        GamepadInputMath.applyDeadzone(snapshot.leftX, snapshot.leftY, GamepadSettings.getDeadzone(), this.stick);
        this.keyboard.update(menu, this.stick[0], this.stick[1], now);

        for (int i = 0; i < this.all.length && this.attached; i++)
        {
            int index = i;
            boolean isDown = snapshot.isDown(this.all[i]);
            boolean wasDown = this.down[i];

            this.down[i] = isDown;

            if (!isDown)
            {
                this.release(menu, i, menu.context.mouseX, menu.context.mouseY);
            }
            else if (this.keyboard.isOpen() && this.pressed[i] == null && (!wasDown || this.repeats[i].poll(now)))
            {
                if (!wasDown)
                {
                    this.repeats[i].start(now);
                }

                this.dispatch(() -> this.keyboard.press(menu, this.getDispatcher(), this.all[index], wasDown));
            }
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

        if (!this.attached)
        {
            return;
        }

        if (press.binding().is(GamepadAction.RADIAL_MENU) && this.radial.isOpen())
        {
            this.pick(menu, x, y);
        }
        else if (press.binding().is(GamepadAction.LEFT_CLICK) && GamepadSettings.hasScreenKeyboard())
        {
            this.keyboard.open(menu);
        }
    }

    /** Does the action of the ring that was pointed at, as a press that is let go right away. */
    private void pick(UIBaseMenu menu, int x, int y)
    {
        GamepadBinding binding = this.radial.pick();

        this.dispatch(() -> this.getDispatcher().release(menu, this.getDispatcher().press(menu, binding, x, y), x, y));

        /* The rest of what an action may do needs its button to be held */
        if (this.attached && !binding.is(GamepadAction.RADIAL_MENU))
        {
            this.act(menu, binding, System.currentTimeMillis());
        }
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
