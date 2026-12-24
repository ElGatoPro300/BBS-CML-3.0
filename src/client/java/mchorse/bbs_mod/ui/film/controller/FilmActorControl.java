package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.EditorSpectatorHelper;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.input.GamepadSettings;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.input.MouseLookTracker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.util.InputUtil;

import org.joml.Vector2f;

import io.netty.util.collection.IntObjectMap;

import java.util.ArrayList;
import java.util.List;

/**
 * Actor puppeteer control: controlled entity, mouse modes/sticks, and control HUD guides.
 *
 * <p>Recording session and onion math stay on {@link UIFilmController} /
 * {@link FilmEditorController}.</p>
 */
public class FilmActorControl
{
    public interface Host
    {
        UIContext uiContext();

        UIFilmPanel panel();

        IEntity currentEntity();

        IntObjectMap<IEntity> entities();

        boolean isRecording();

        void stopRecording();

        void insertFrame();

        boolean isInstantKeyframes();
    }

    /** Groups of the modes in which the mouse fills a pair of variables. */
    private static final List<String> MOUSE_GROUPS = List.of(
        ReplayKeyframes.GROUP_LEFT_STICK,
        ReplayKeyframes.GROUP_RIGHT_STICK,
        ReplayKeyframes.GROUP_TRIGGERS,
        ReplayKeyframes.GROUP_EXTRA1,
        ReplayKeyframes.GROUP_EXTRA2
    );

    private final Host host;

    private IEntity controlled;
    private final MouseLookTracker look = new MouseLookTracker();
    private int mouseMode;
    private final Vector2f mouseStick = new Vector2f();
    private final FilmGamepadSticks gamepadSticks = new FilmGamepadSticks();

    private IEntity previousEntity;
    private Form playerForm;

    private boolean flightModified;
    private boolean wasAllowFlying;
    private boolean wasFlying;

    public FilmActorControl(Host host)
    {
        this.host = host;
    }

    public IEntity getControlled()
    {
        return this.controlled;
    }

    public boolean isControlling()
    {
        return this.controlled != null;
    }

    public int getMouseMode()
    {
        return this.mouseMode % 6;
    }

    public boolean isMouseLookMode()
    {
        return this.getMouseMode() == 0;
    }

    public FilmGamepadSticks getGamepadSticks()
    {
        return this.gamepadSticks;
    }

    /** Whether the sticks and triggers of a gamepad fill the variables of the actor. */
    public boolean isRecordingGamepad()
    {
        return !this.isMouseLookMode() || GamepadSettings.isRecordingSticks();
    }

    private boolean isExtraMode()
    {
        return this.getMouseMode() >= 4;
    }

    /** @return the groups of keyframes that the mouse, or the gamepad, fills right now */
    public List<String> getInputGroups()
    {
        List<String> groups = new ArrayList<>();
        int mode = this.getMouseMode();

        if (mode == 0)
        {
            groups.add(ReplayKeyframes.GROUP_POSITION);
            groups.add(ReplayKeyframes.GROUP_ROTATION);
        }

        if (this.isRecordingGamepad() && this.gamepadSticks.isUsed())
        {
            groups.addAll(FilmGamepadSticks.getGroups(this.isExtraMode()));
        }
        else if (mode != 0)
        {
            groups.add(MOUSE_GROUPS.get(mode - 1));
        }

        return groups;
    }

    public void setMouseMode(int mode)
    {
        mode %= 6;

        this.gamepadSticks.yield();

        if (!ClientNetwork.isIsBBSModOnServer() && mode == 0)
        {
            mode = 1;

            this.host.uiContext().notifyError(UIKeys.FILM_CONTROLLER_SERVER_WARNING);
        }

        this.mouseMode = mode;

        if (this.controlled != null)
        {
            /* Restore value of the mouse stick */
            int index = this.getMouseMode() - 1;

            if (index >= 0)
            {
                float[] variables = this.controlled.getExtraVariables();

                this.mouseStick.set(variables[index * 2 + 1], variables[index * 2]);
            }
        }
    }

    public void toggleMousePointer(boolean disable)
    {
        DetachedWindowManager manager = BBSModClient.getWindows();
        DetachedWindow window = manager.getInputWindow();

        if (window == null)
        {
            this.toggleMousePointerInternal(disable);
            return;
        }

        try (DetachedWindowManager.Scope scope = manager.scope(window, false))
        {
            this.toggleMousePointerInternal(disable);
        }
    }

    private void toggleMousePointerInternal(boolean disable)
    {
        this.look.reset();

        if (disable)
        {
            this.host.panel().getFlightLook().yieldToActor();
            Window.setCursorCaptured(true);
        }
        else if (!this.host.panel().getFlightLook().captureIfAvailable())
        {
            Window.setCursorCaptured(false);
        }
    }

    public void toggleControl()
    {
        this.host.uiContext().unfocus();

        if (this.host.panel().replayEditor.isVisible())
        {
            this.host.panel().replayEditor.pickPlayerCategory();
        }

        boolean replacePlayer = ClientNetwork.isIsBBSModOnServer();
        IntObjectMap<IEntity> entities = this.host.entities();

        if (this.controlled != null)
        {
            if (replacePlayer && this.previousEntity != null)
            {
                this.controlled.setForm(this.playerForm);
                this.controlled.setPlayerAnimationState(null);

                entities.put(CollectionUtils.getKey(entities, this.controlled), this.previousEntity);
                this.previousEntity = null;
            }

            this.controlled = null;
            this.restoreControlFlight();
            EditorSpectatorHelper.resumeAfterControl();
        }
        else if (this.host.panel().replayEditor.replaysList.replays.isSelected())
        {
            this.controlled = this.host.currentEntity();

            if (replacePlayer && this.controlled != null)
            {
                MCEntity player = Morph.getMorph(MinecraftClient.getInstance().player).entity;
                this.playerForm = player.getForm();
                this.previousEntity = this.controlled;

                /* Actor and normal replays start the same way: the control continues from the state of the
                 * replay at that tick (running, falling), so taking over, or recording again, has no jump.
                 * The recorded animation state is dropped, as it would pin the swing, bow, shield and eating
                 * poses while controlling */
                player.copy(this.controlled);
                player.setPlayerAnimationState(null);

                PlayerUtils.teleport(this.controlled.getX(), this.controlled.getY(), this.controlled.getZ(), this.controlled.getHeadYaw(), this.controlled.getBodyYaw(), this.controlled.getPitch());
                entities.put(CollectionUtils.getKey(entities, this.controlled), player);

                this.controlled = player;
                this.applyGroundControlFlight();
            }

            /* Spectator cannot attack, use a shield or take damage: leave it while controlling */
            EditorSpectatorHelper.suspendForControl();
        }

        this.setMouseMode(this.mouseMode);
        this.toggleMousePointer(this.controlled != null);

        if (this.controlled != null)
        {
            /* A second grab on the next client tick re-centers and re-primes after the
             * UI click that toggled control, in case a stale Mouse frame follows the warp */
            MinecraftClient.getInstance().execute(this::regrabControlMouse);
        }

        if (this.controlled == null && this.host.isRecording())
        {
            this.host.stopRecording();
        }
    }

    private void regrabControlMouse()
    {
        if (this.controlled != null)
        {
            this.toggleMousePointer(true);
        }
    }

    /**
     * Remember and clear creative flight so the first control tick is grounded.
     */
    private void applyGroundControlFlight()
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (this.flightModified || player == null)
        {
            return;
        }

        this.wasAllowFlying = player.getAbilities().allowFlying;
        this.wasFlying = player.getAbilities().flying;
        this.flightModified = true;

        player.getAbilities().allowFlying = false;
        player.getAbilities().flying = false;
        player.sendAbilitiesUpdate();
    }

    private void restoreControlFlight()
    {
        if (!this.flightModified)
        {
            return;
        }

        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player != null)
        {
            player.getAbilities().allowFlying = this.wasAllowFlying;
            player.getAbilities().flying = this.wasFlying;
            player.sendAbilitiesUpdate();
        }

        this.flightModified = false;
    }

    public boolean canControl()
    {
        UIContext context = this.host.uiContext();

        return this.controlled != null && context != null && !UIOverlay.has(context);
    }

    public boolean canControlWithKeyboard(InputUtil.Key utilKey)
    {
        if (!ClientNetwork.isIsBBSModOnServer())
        {
            return false;
        }

        GameOptions options = MinecraftClient.getInstance().options;

        return options.forwardKey.getDefaultKey() == utilKey
            || options.backKey.getDefaultKey() == utilKey
            || options.leftKey.getDefaultKey() == utilKey
            || options.rightKey.getDefaultKey() == utilKey
            || options.sneakKey.getDefaultKey() == utilKey
            || options.sprintKey.getDefaultKey() == utilKey
            || options.jumpKey.getDefaultKey() == utilKey;
    }

    public void updateControls()
    {
        IEntity controller = this.controlled;

        /* The controlled player is a wrapped real entity that the film never updates, so its previous
         * velocity would stay at the one copied from the replay and keep the run animation going
         * after the player stopped or hit a wall */
        if (controller instanceof MCEntity)
        {
            controller.update();
        }

        if (this.isRecordingGamepad() && this.gamepadSticks.isUsed())
        {
            this.gamepadSticks.write(controller.getExtraVariables(), this.isExtraMode());
        }
        else if (!this.isMouseLookMode())
        {
            int index = this.getMouseMode() - 1;
            float[] extraVariables = controller.getExtraVariables();

            extraVariables[index * 2] = this.mouseStick.y;
            extraVariables[index * 2 + 1] = this.mouseStick.x;
        }

        if (this.host.isInstantKeyframes())
        {
            this.host.insertFrame();
        }
    }

    /**
     * Apply mouse deltas while controlling (look or stick), then store last mouse.
     */
    public void handleControlMouse(int x, int y)
    {
        if (this.canControl())
        {
            if (!this.look.sample(x, y))
            {
                return;
            }

            if (this.isMouseLookMode() && ClientNetwork.isIsBBSModOnServer())
            {
                float cursorDeltaX = (float) this.look.getDeltaX() / 2F;
                float cursorDeltaY = (float) this.look.getDeltaY() / 2F;

                MinecraftClient.getInstance().player.changeLookDirection(cursorDeltaX, cursorDeltaY);
            }
            else
            {
                /* Control sticks and triggers variables */
                float sensitivity = 100F;

                float xx = (float) this.look.getDeltaY() / sensitivity;
                float yy = (float) this.look.getDeltaX() / sensitivity;

                if (xx != 0F || yy != 0F)
                {
                    this.gamepadSticks.yield();
                }

                this.mouseStick.add(xx, yy);
                this.mouseStick.x = MathUtils.clamp(this.mouseStick.x, -1F, 1F);
                this.mouseStick.y = MathUtils.clamp(this.mouseStick.y, -1F, 1F);
            }
        }
        else
        {
            this.look.reset();
        }
    }

    /**
     * Stick / trigger guide overlay while controlling (not recording badge).
     */
    public void renderStickGuides(UIContext context, Area area)
    {
        if (this.controlled == null)
        {
            return;
        }

        int mode = this.getMouseMode();

        if (mode <= 0)
        {
            return;
        }

        int color = Colors.setA(Colors.WHITE, 0.5F);
        boolean gamepad = this.gamepadSticks.isUsed();
        String label = UIKeys.FILM_GROUPS_LEFT_STICK.get();

        if (gamepad)
        {
            label = UIKeys.FILM_GROUPS_GAMEPAD.get();
        }
        else if (mode == 2)
        {
            label = UIKeys.FILM_GROUPS_RIGHT_STICK.get();
        }
        else if (mode == 3)
        {
            label = UIKeys.FILM_GROUPS_TRIGGERS.get();
        }
        else if (mode == 4)
        {
            label = UIKeys.FILM_GROUPS_EXTRA_1.get();
        }
        else if (mode == 5)
        {
            label = UIKeys.FILM_GROUPS_EXTRA_2.get();
        }

        context.batcher.textCard(label, area.x + 5, area.ey() - 5 - context.batcher.getFont().getHeight(), Colors.WHITE, BBSSettings.primaryColor(Colors.A100));

        if (gamepad)
        {
            this.gamepadSticks.renderGuides(context, area, this.isExtraMode(), color);

            return;
        }

        int ww = (int) (Math.min(area.w, area.h) * 0.75F);
        int hh = ww;
        int x = area.x + (area.w - ww) / 2;
        int y = area.y + (area.h - hh) / 2;

        context.batcher.outline(x, y, x + ww, y + hh, color);

        int bx = area.x + area.w / 2 + (int) ((this.mouseStick.y) * ww / 2);
        int by = area.y + area.h / 2 + (int) ((this.mouseStick.x) * hh / 2);

        context.batcher.box(bx - 4, by - 4, bx + 4, by + 4, color);
    }
}
