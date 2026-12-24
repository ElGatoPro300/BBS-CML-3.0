package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmActorControl;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadMotion;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.GyroAim;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;

/**
 * Moves the camera in flight and the controlled actor with the sticks.
 */
final class GamepadDriver
{
    /** Degrees the game turns the player for every unit it is given. */
    private static final float DEGREES_PER_LOOK_UNIT = 0.15F;

    /** Worn triggers don't come back to zero. */
    private static final float TRIGGER_DEADZONE = 0.05F;

    private final GamepadMotion motion;
    private final float[] move = new float[2];
    private final float[] look = new float[2];
    private final float[] gyro = new float[GamepadDevice.GYRO_AXES];
    private final GyroAim aim = new GyroAim();
    /** Whether the gyroscope looks in this frame. */
    private boolean aiming;

    GamepadDriver(GamepadMotion motion)
    {
        this.motion = motion;
    }

    /**
     * Follows the gyroscope every frame, also while nothing is driven: that is when the gamepad rests
     * and it can find its zero.
     */
    void sense(GamepadDevice device, boolean stopped, float delta)
    {
        boolean read = device.readGyro(this.gyro);

        if (read)
        {
            this.aim.update(this.gyro[0], this.gyro[1], delta);
        }
        else
        {
            this.aim.reset();
        }

        this.aiming = read && !stopped;
    }

    /** @param lift from -1 (down) to 1 (up) */
    void fly(UIBaseMenu menu, GamepadSnapshot snapshot, float lift, float delta)
    {
        this.shape(snapshot);
        this.scaleLook(delta);

        if (this.move[0] == 0F && this.move[1] == 0F && this.look[0] == 0F && this.look[1] == 0F && lift == 0F)
        {
            return;
        }

        float yaw = MathUtils.toRad(this.look[0]);
        float pitch = MathUtils.toRad(this.look[1]);
        UIFilmPanel film = GamepadContexts.getFilm(menu);

        if (film != null && film.getController().getPovMode() == UIFilmController.CAMERA_MODE_ORBIT)
        {
            film.getController().orbit.fly(-this.move[0], lift, -this.move[1], yaw, pitch, delta);

            return;
        }

        OrbitCamera orbit = film != null ? film.dashboard.orbit : (menu instanceof UIDashboard dashboard ? dashboard.orbit : null);

        if (orbit != null)
        {
            orbit.fly(-this.move[0], lift, -this.move[1], yaw, pitch, delta);
        }
    }

    void control(UIFilmPanel film, GamepadSnapshot snapshot, boolean sprinting, float delta)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        FilmActorControl control = film.getController().actorControl;

        this.motion.clear();

        if (!control.canControl())
        {
            return;
        }

        if (control.isRecordingGamepad())
        {
            /* What is recorded is where the sticks are, without the curve that makes them easier to aim with */
            GamepadInputMath.applyDeadzone(snapshot.leftX, snapshot.leftY, GamepadSettings.getDeadzone(), this.move);
            GamepadInputMath.applyDeadzone(snapshot.rightX, snapshot.rightY, GamepadSettings.getDeadzone(), this.look);

            control.getGamepadSticks().set(this.move[0], this.move[1], this.look[0], this.look[1], this.getTrigger(snapshot.leftTrigger), this.getTrigger(snapshot.rightTrigger));
        }

        /* As with the mouse, the player is only the actor when the server has the mod */
        if (player == null || !control.isMouseLookMode() || !ClientNetwork.isIsBBSModOnServer())
        {
            return;
        }

        this.shape(snapshot);
        this.scaleLook(delta);
        this.motion.set(-this.move[1], -this.move[0], sprinting);

        if (this.look[0] != 0F || this.look[1] != 0F)
        {
            player.turn(this.look[0] / DEGREES_PER_LOOK_UNIT, this.look[1] / DEGREES_PER_LOOK_UNIT);
        }
    }

    /** Lets go of the sticks of the controlled actor. */
    void rest(UIBaseMenu menu)
    {
        UIFilmPanel film = GamepadContexts.getFilm(menu);

        this.motion.clear();

        if (film != null)
        {
            film.getController().actorControl.getGamepadSticks().rest();
        }
    }

    /** @return whether the button is a trigger that fills its channel, and so does nothing else */
    boolean isRecorded(UIBaseMenu menu, GamepadButton button)
    {
        UIFilmPanel film = GamepadContexts.getFilm(menu);

        return (button == GamepadButton.LT || button == GamepadButton.RT) && film != null && !film.getController().actorControl.isMouseLookMode();
    }

    /** Does what the actions of the actor that aren't a key nor a mouse button do. */
    void act(UIBaseMenu menu, GamepadBinding binding)
    {
        UIFilmPanel film = GamepadContexts.getFilm(menu);

        if (film == null || !film.getController().canControl())
        {
            return;
        }

        if (binding.is(GamepadAction.SLOT_PREVIOUS))
        {
            this.changeSlot(-1);
        }
        else if (binding.is(GamepadAction.SLOT_NEXT))
        {
            this.changeSlot(1);
        }
        else if (binding.is(GamepadAction.STICK_MODE))
        {
            film.getController().actorControl.setMouseMode(film.getController().actorControl.getMouseMode() + 1);
        }
    }

    private float getTrigger(float value)
    {
        return value < TRIGGER_DEADZONE ? 0F : value;
    }

    private void changeSlot(int direction)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            /* A wheel moved up goes to the previous slot */
            Inventory inventory = player.getInventory();

            inventory.setSelectedSlot(ScrollWheelHandler.getNextScrollWheelSelection(-direction, inventory.getSelectedSlot(), Inventory.getSelectionSize()));
        }
    }

    private void shape(GamepadSnapshot snapshot)
    {
        float deadzone = GamepadSettings.getDeadzone();

        GamepadInputMath.shapeStick(snapshot.leftX, snapshot.leftY, deadzone, this.move);
        GamepadInputMath.shapeStick(snapshot.rightX, snapshot.rightY, deadzone, this.look);
    }

    /** Turns the right stick into the degrees of this frame, and adds the ones of the gyroscope. */
    private void scaleLook(float delta)
    {
        float speed = GamepadSettings.getLookSpeed() * delta;

        this.look[0] *= speed;
        this.look[1] *= GamepadSettings.isLookInverted() ? -speed : speed;

        if (this.aiming)
        {
            this.look[0] += this.aim.getYaw() * GamepadSettings.getGyroSensitivity();
            this.look[1] += this.aim.getPitch() * GamepadSettings.getGyroSensitivity();
        }
    }
}
