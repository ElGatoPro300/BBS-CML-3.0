package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.input.GamepadMotion;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Moves the camera in flight and the controlled actor with the sticks.
 */
final class GamepadDriver
{
    /** Degrees the game turns the player for every unit it is given. */
    private static final float DEGREES_PER_LOOK_UNIT = 0.15F;

    private final GamepadMotion motion;
    private final float[] move = new float[2];
    private final float[] look = new float[2];

    GamepadDriver(GamepadMotion motion)
    {
        this.motion = motion;
    }

    /** @param lift from -1 (down) to 1 (up) */
    void fly(UIBaseMenu menu, GamepadSnapshot snapshot, float lift, float delta)
    {
        this.read(snapshot, delta);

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
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        /* As with the mouse, the player is only the actor when the server has the mod */
        if (player == null || !ClientNetwork.isIsBBSModOnServer() || !film.getController().canControl())
        {
            this.motion.clear();

            return;
        }

        this.read(snapshot, delta);
        this.motion.set(-this.move[1], -this.move[0], sprinting);

        if (this.look[0] != 0F || this.look[1] != 0F)
        {
            player.changeLookDirection(this.look[0] / DEGREES_PER_LOOK_UNIT, this.look[1] / DEGREES_PER_LOOK_UNIT);
        }
    }

    void changeSlot(int direction)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player != null)
        {
            /* A wheel moved up goes to the previous slot */
            player.getInventory().scrollInHotbar(-direction);
        }
    }

    private void read(GamepadSnapshot snapshot, float delta)
    {
        float deadzone = GamepadSettings.getDeadzone();
        float speed = GamepadSettings.getLookSpeed() * delta;

        GamepadInputMath.shapeStick(snapshot.leftX, snapshot.leftY, deadzone, this.move);
        GamepadInputMath.shapeStick(snapshot.rightX, snapshot.rightY, deadzone, this.look);

        this.look[0] *= speed;
        this.look[1] *= GamepadSettings.isLookInverted() ? -speed : speed;
    }
}
