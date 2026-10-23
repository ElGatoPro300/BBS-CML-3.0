package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.EditorSpectatorHelper;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.PlayerUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;

import org.joml.Vector2f;
import org.joml.Vector2i;

import org.lwjgl.glfw.GLFW;

import io.netty.util.collection.IntObjectMap;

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

    private final Host host;

    private IEntity controlled;
    private final Vector2i lastMouse = new Vector2i();
    private int mouseMode;
    private final Vector2f mouseStick = new Vector2f();

    private boolean lookPrimed;
    private boolean actorReplay;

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

    public void setMouseMode(int mode)
    {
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
        Window window = MinecraftClient.getInstance().getWindow();

        this.lookPrimed = false;

        if (disable)
        {
            /* Center before DISABLED so look deltas are not relative to the UI click */
            mchorse.bbs_mod.graphics.window.Window.centerCursor();
            GLFW.glfwSetInputMode(window.getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);

            Mouse mouse = MinecraftClient.getInstance().mouse;

            this.lastMouse.set((int) mouse.getX(), (int) mouse.getY());
        }
        else
        {
            GLFW.glfwSetInputMode(window.getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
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
            this.actorReplay = false;
            this.restoreControlFlight();
            EditorSpectatorHelper.resumeAfterControl();
        }
        else if (this.host.panel().replayEditor.replaysList.replays.isSelected())
        {
            this.controlled = this.host.currentEntity();

            if (replacePlayer && this.controlled != null)
            {
                MCEntity player = Morph.getMorph(MinecraftClient.getInstance().player).entity;
                Integer key = CollectionUtils.getKey(entities, this.controlled);
                Replay replay = key == null || this.host.panel().getData() == null ? null : CollectionUtils.getSafe(this.host.panel().getData().replays.getList(), key);

                this.playerForm = player.getForm();
                this.previousEntity = this.controlled;

                this.actorReplay = replay != null && replay.actor.get();

                if (this.actorReplay)
                {
                    this.setupActorControlPlayer(player, this.controlled);
                }
                else
                {
                    player.copy(this.controlled);

                    /* copy() pins the replay's recorded animation state on the player, which
                     * would freeze the swing, bow, shield and eating poses while controlling */
                    player.setPlayerAnimationState(null);
                }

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
     * An actor replay must not copy the replay physics onto the live player: recorded
     * animation state, velocity and sprint are playback data, and the puppet should
     * start from a neutral player and then be driven by real input.
     */
    private void setupActorControlPlayer(MCEntity player, IEntity replayEntity)
    {
        player.setForm(replayEntity.getForm());
        player.setSprinting(false);
        player.setPlayerAnimationState(null);
        player.setVelocity(0F, 0F, 0F);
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

        if (!this.isMouseLookMode())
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
            if (!this.lookPrimed)
            {
                /* First frame after the grab: arm the baseline and apply no delta */
                this.lookPrimed = true;
            }
            else if (this.isMouseLookMode() && ClientNetwork.isIsBBSModOnServer())
            {
                float cursorDeltaX = (x - this.lastMouse.x) / 2F;
                float cursorDeltaY = (y - this.lastMouse.y) / 2F;

                MinecraftClient.getInstance().player.changeLookDirection(cursorDeltaX, cursorDeltaY);
            }
            else
            {
                /* Control sticks and triggers variables */
                float sensitivity = 100F;

                float xx = (y - this.lastMouse.y) / sensitivity;
                float yy = (x - this.lastMouse.x) / sensitivity;

                this.mouseStick.add(xx, yy);
                this.mouseStick.x = MathUtils.clamp(this.mouseStick.x, -1F, 1F);
                this.mouseStick.y = MathUtils.clamp(this.mouseStick.y, -1F, 1F);
            }
        }

        this.lastMouse.set(x, y);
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

        String label = UIKeys.FILM_GROUPS_LEFT_STICK.get();

        if (mode == 2)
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

        int ww = (int) (Math.min(area.w, area.h) * 0.75F);
        int hh = ww;
        int x = area.x + (area.w - ww) / 2;
        int y = area.y + (area.h - hh) / 2;
        int color = Colors.setA(Colors.WHITE, 0.5F);

        context.batcher.outline(x, y, x + ww, y + hh, color);

        int bx = area.x + area.w / 2 + (int) ((this.mouseStick.y) * ww / 2);
        int by = area.y + area.h / 2 + (int) ((this.mouseStick.x) * hh / 2);

        context.batcher.box(bx - 4, by - 4, bx + 4, by + 4, color);
    }
}
