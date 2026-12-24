package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.IViewport;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.IViewportStack;
import mchorse.bbs_mod.ui.framework.input.GamepadInputController;
import mchorse.bbs_mod.ui.framework.input.GamepadPointer;
import mchorse.bbs_mod.ui.framework.input.TouchInputController;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.renderers.InputRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;

import com.mojang.renderpearl.api.pipeline.CompareOp;

/**
 * Base class for GUI screens using this framework
 */
public abstract class UIBaseMenu
{
    public static boolean renderAxes = true;

    public static boolean shouldRenderAxes()
    {
        return renderAxes && !isHideGizmoHeld();
    }

    public static boolean isHideGizmoHeld()
    {
        return Keys.TRANSFORMATIONS_HIDE_GIZMO.isHeld();
    }

    private static InputRenderer inputRenderer = new InputRenderer();

    private UIRootElement root;
    public UIElement main;
    public UIElement overlay;
    public UIContext context;
    public Area viewport = new Area();

    public int width;
    public int height;

    /** Last cursor this menu pushed to the window; owned here so it is not process-global. */
    private Cursors.Cursor appliedCursor = Cursors.Cursor.ARROW;
    private final TouchInputController touchInput = new TouchInputController();
    private final GamepadInputController gamepadInput = new GamepadInputController();

    public UIBaseMenu()
    {
        this.context = new UIContext(this);

        this.root = new UIRootElement(this.context);
        this.root.markContainer().full(this.viewport);

        this.main = new UIElement();
        this.main.full(this.viewport);
        this.overlay = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (!this.getChildren().isEmpty())
                {
                    context.batcher.flush();
                    DepthConvention.clearDepth();
                }

                super.render(context);
            }
        };
        this.overlay.full(this.viewport);
        this.root.add(this.main, this.overlay);

        UIElement popka = new UIElement();

        popka.keys().register(Keys.KEYBINDS, () -> this.context.toggleKeybinds());
        popka.keys().register(Keys.TRANSFORMATIONS_TOGGLE_AXES, () -> renderAxes = !renderAxes);
        this.root.add(popka);

        this.context.keybinds.relative(this.viewport).wh(0.5F, 1F);
    }

    public UIRootElement getRoot()
    {
        return this.root;
    }

    public boolean canHideHUD()
    {
        return true;
    }

    public boolean canPause()
    {
        return true;
    }

    public boolean canRefresh()
    {
        return true;
    }

    public void onOpen(UIBaseMenu oldMenu)
    {
        /* No entrance fade here: the editor viewport is a texture of the live world, so fading the
         * menu would dim the scene and make replays look late or missing on every re-entry */
    }

    public void onClose(UIBaseMenu nextMenu)
    {
        this.releaseVirtualInput();

        /* Finish any window close that was still animating, so its callback still runs */
        this.context.runDeferred();

        /* Otherwise the last cursor a BBS element asked for follows you into the game */
        this.appliedCursor = Cursors.apply(Cursors.Cursor.ARROW, this.appliedCursor);

        /* A focused textbox started SDL text input; don't leave it running in game */
        this.context.composition.setTyping(false);
    }

    /** Lets go of what the gamepad and the fingers hold here, for when the menu stops receiving input. */
    public void releaseVirtualInput()
    {
        this.touchInput.cancel(this);
        this.gamepadInput.detach(this);
    }

    public void update()
    {
        this.context.update();
    }

    public void resize()
    {
        this.resize(this.width, this.height);
    }

    public void resize(int width, int height)
    {
        this.width = width;
        this.height = height;

        this.viewport.set(0, 0, this.width, this.height);
        this.viewportSet();

        this.context.pushViewport(this.viewport);
        this.root.resize();
        this.context.popViewport();
    }

    protected void viewportSet()
    {}

    public boolean mouseClicked(int mouseX, int mouseY, int mouseButton)
    {
        boolean result = false;

        if (!this.gamepadInput.isDispatching() && this.touchInput.onMouseClicked(this, mouseX, mouseY, mouseButton))
        {
            return true;
        }

        if (!this.touchInput.isPointing())
        {
            this.gamepadInput.onMouseClicked(this);
        }

        this.context.setMouse(mouseX, mouseY, mouseButton);

        if (this.handleControlCaptureMouse(mouseButton, true))
        {
            return true;
        }

        if (this.root.isEnabled())
        {
            this.context.pushViewport(this.viewport);

            IUIElement element = this.root.mouseClicked(this.context);

            this.context.popViewport();

            result = element != null;
        }

        return result;
    }

    public boolean mouseScrolled(int x, int y, double h, double v)
    {
        boolean result = false;

        this.context.setMouseWheel(x, y, v, h);

        if (this.root.isEnabled())
        {
            this.context.pushViewport(this.viewport);

            IUIElement element = this.root.mouseScrolled(this.context);

            this.context.popViewport();

            result = element != null;
        }

        return result;
    }

    /** Drags the surface under the cursor by an amount of pixels, instead of by notches of a wheel. */
    public boolean mouseDragScrolled(int x, int y, int dx, int dy)
    {
        this.context.setDragScroll(dx, dy);

        try
        {
            return this.mouseScrolled(x, y, 0D, 0D);
        }
        finally
        {
            this.context.clearDragScroll();
        }
    }

    /**
     * Film actor control captures LMB/RMB for vanilla attack/use while the OS cursor is
     * hidden. Override in menus that host the film editor.
     */
    protected boolean handleControlCaptureMouse(int button, boolean pressed)
    {
        return false;
    }

    /**
     * When true, rendering and hover use a parked mouse position, so the invisible
     * control cursor cannot highlight widgets.
     */
    protected boolean shouldParkMouseWhileControlling()
    {
        return false;
    }

    public boolean mouseReleased(int mouseX, int mouseY, int mouseButton)
    {
        if (this.handleControlCaptureMouse(mouseButton, false))
        {
            return true;
        }

        if (!this.gamepadInput.isDispatching() && this.touchInput.onMouseReleased(this, mouseX, mouseY, mouseButton))
        {
            return true;
        }

        boolean result = false;

        this.context.setMouse(mouseX, mouseY, mouseButton);

        if (this.root.isEnabled())
        {
            this.context.pushViewport(this.viewport);

            IUIElement element = this.root.mouseReleased(this.context);

            this.context.popViewport();

            result = element != null;
        }

        Gizmo.INSTANCE.stop();

        return result;
    }

    public boolean handleKey(int key, int scanCode, int action, int mods)
    {
        if (action == InputCodes.PRESS && !this.gamepadInput.isDispatching())
        {
            inputRenderer.keyPressed(this.context, key);
        }

        this.context.setKeyEvent(key, scanCode, action);

        IUIElement element = this.root.keyPressed(this.context);

        if (this.root.isEnabled() && element != null)
        {
            return true;
        }

        if (this.context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.closeMenu();

            return true;
        }

        return false;
    }

    public void recordGamepadButton(GamepadButton button)
    {
        inputRenderer.gamepadButtonPressed(this.context, button);
    }

    public void recordGamepadScroll(int scroll)
    {
        inputRenderer.setGamepadScroll(scroll);
    }

    public void handleTextInput(int key)
    {
        this.context.setKeyTyped((char) key);

        if (this.root.isEnabled())
        {
            this.root.textInput(this.context);
        }
    }

    /**
     * This method is called when this screen is about to get closed
     */
    protected void closeMenu()
    {
        Minecraft.getInstance().gui.setScreen(null);
    }

    public void closeThisMenu()
    {
        this.closeMenu();
    }

    public void renderDefaultBackground()
    {
        this.context.batcher.box(0, 0, this.width, this.height, Colors.A50);
    }

    public void renderMenu(UIRenderingContext context, int mouseX, int mouseY)
    {
        GamepadPointer pointer = BBSModClient.getGamepad().getPointer();

        this.touchInput.update(this, mouseX, mouseY, this.shouldParkMouseWhileControlling());
        this.gamepadInput.poll(this, mouseX, mouseY, this.shouldParkMouseWhileControlling());

        /* Asked again, as a button of the gamepad may have just started or ended the control */
        if (this.shouldParkMouseWhileControlling())
        {
            mouseX = mouseY = -1;
        }
        else if (pointer.isActive(this))
        {
            mouseX = pointer.getX();
            mouseY = pointer.getY();
        }

        GlState._depthFunc(CompareOp.ALWAYS_PASS);

        this.context.runDeferred();
        this.context.resetMatrix();
        this.context.setMouse(mouseX, mouseY);
        this.context.resetCursor();

        this.preRenderMenu(context);

        if (this.root.isVisible())
        {
            this.context.reset();
            this.context.pushViewport(this.viewport);

            this.root.render(this.context);

            this.context.popViewport();
            this.context.postRender();
        }

        if (this.main.isVisible())
        {
            inputRenderer.render(this, mouseX, mouseY);
        }

        this.appliedCursor = Cursors.apply(this.context.getCursor(), this.appliedCursor);

        CoopSessionClient.pollPopupKeys();

        if (CoopSessionClient.pendingInvite != null)
        {
            CoopSessionClient.renderPopup(this.context.batcher, this.width, this.height);
        }

        this.context.composition.render(this.width);
        this.touchInput.render(this);
        this.gamepadInput.render(this);
        this.postRenderMenu(context);

        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
    }

    protected void preRenderMenu(UIRenderingContext context)
    {}

    protected void postRenderMenu(UIRenderingContext context)
    {}

    public void startRenderFrame(float tickDelta)
    {}

    public void renderInWorld(AbstractLevelRenderContext context)
    {}

    public static class UIRootElement extends UIElement implements IViewport
    {
        private UIContext context;

        public UIRootElement(UIContext context)
        {
            super();

            this.context = context;

            this.markContainer();
        }

        public UIContext getContext()
        {
            return this.context;
        }

        @Override
        public void apply(IViewportStack stack)
        {
            stack.pushViewport(this.area);
        }

        @Override
        public void unapply(IViewportStack stack)
        {
            stack.popViewport();
        }
    }
}
