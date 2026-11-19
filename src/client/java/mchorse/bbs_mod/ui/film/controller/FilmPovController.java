package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.pov.PovCameraRig;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.RayTracing;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * POV mode state, orbit-mode chrome, and first/third-person camera follow.
 *
 * <p>{@link OrbitFilmCameraController} stays separate; this type owns mode index + follow math.</p>
 */
public class FilmPovController
{
    public interface Host
    {
        UIContext uiContext();

        UIFilmPanel panel();

        FilmActorControl actorControl();

        OrbitFilmCameraController orbit();

        IEntity currentEntity();
    }

    private final Host host;

    private int pov;

    public FilmPovController(Host host)
    {
        this.host = host;
    }

    public int getPovMode()
    {
        return this.pov % 6;
    }

    public void setPov(int pov)
    {
        this.pov = pov;
        this.host.orbit().enabled = this.getPovMode() > 1;
    }

    public Icon getOrbitModeIcon()
    {
        return this.getOrbitModeIcon(this.getPovMode());
    }

    public Icon getOrbitModeIcon(int povMode)
    {
        if (povMode == UIFilmController.CAMERA_MODE_FREE) return Icons.REFRESH;
        else if (povMode == UIFilmController.CAMERA_MODE_ORBIT) return Icons.ORBIT;
        else if (povMode == UIFilmController.CAMERA_MODE_FIRST_PERSON) return Icons.VISIBLE;
        else if (povMode == UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK) return Icons.ARROW_UP;
        else if (povMode == UIFilmController.CAMERA_MODE_THIRD_PERSON_FRONT) return Icons.ARROW_DOWN;

        return Icons.CAMERA;
    }

    public void toggleOrbitMode()
    {
        if (this.host.actorControl().isControlling())
        {
            this.setPov(this.pov + (Window.isShiftPressed() ? -1 : 1));

            return;
        }

        this.host.uiContext().replaceContextMenu((menu) ->
        {
            menu.autoKeys();

            menu.action(this.getOrbitModeIcon(0), UIKeys.FILM_REPLAY_ORBIT_CAMERA, this.pov == UIFilmController.CAMERA_MODE_CAMERA, () -> this.setPov(0));
            menu.action(this.getOrbitModeIcon(1), UIKeys.FILM_REPLAY_ORBIT_FREE, this.pov == UIFilmController.CAMERA_MODE_FREE, () -> this.setPov(1));
            menu.action(this.getOrbitModeIcon(2), UIKeys.FILM_REPLAY_ORBIT_ORBIT, this.pov == UIFilmController.CAMERA_MODE_ORBIT, () -> this.setPov(2));
            menu.action(this.getOrbitModeIcon(3), UIKeys.FILM_REPLAY_ORBIT_FIRST_PERSON, this.pov == UIFilmController.CAMERA_MODE_FIRST_PERSON, () -> this.setPov(3));
            menu.action(this.getOrbitModeIcon(4), UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_BACK, this.pov == UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK, () -> this.setPov(4));
            menu.action(this.getOrbitModeIcon(5), UIKeys.FILM_REPLAY_ORBIT_THIRD_PERSON_FRONT, this.pov == UIFilmController.CAMERA_MODE_THIRD_PERSON_FRONT, () -> this.setPov(5));
        });
    }

    public void handleCamera(Camera camera, float transition)
    {
        if (!this.host.orbit().enabled)
        {
            return;
        }

        int mode = this.getPovMode();

        if (mode == UIFilmController.CAMERA_MODE_ORBIT)
        {
            this.host.orbit().setup(camera, transition);

            if (!this.host.panel().isFlying())
            {
                camera.fov = BBSSettings.getFov();
            }
        }
        else if (mode != UIFilmController.CAMERA_MODE_FREE)
        {
            this.handleFirstThirdPerson(camera, transition, mode);
        }
    }

    private void handleFirstThirdPerson(Camera camera, float transition, int mode)
    {
        IEntity controller = this.host.currentEntity();

        if (controller == null)
        {
            return;
        }

        Vector3d position = new Vector3d();
        Vector3f rotation = new Vector3f();
        float distance = 5F;

        position.set(controller.getPrevX(), controller.getPrevY(), controller.getPrevZ());
        position.lerp(new Vector3d(controller.getX(), controller.getY(), controller.getZ()), transition);
        position.y += controller.getEyeHeight();

        rotation.set(controller.getPrevPitch(), controller.getPrevHeadYaw(), 0);
        rotation.lerp(new Vector3f(controller.getPitch(), controller.getHeadYaw(), 0), transition);

        rotation.x = MathUtils.toRad(rotation.x);
        rotation.y = MathUtils.toRad(rotation.y);

        if (mode == UIFilmController.CAMERA_MODE_FIRST_PERSON)
        {
            Position pov = new Position();
            float delta = this.host.panel().getRunner().isRunning() || this.host.actorControl().isControlling() ? transition : 0F;

            PovPlaybackFrame frame = PovPlaybackFrame.current(delta);
            if (frame == null)
            {
                PovCameraRig.apply(pov, controller, delta, 0, 0D, 0D, 0D, MathUtils.toDeg(BBSSettings.getFov()));
            }
            else
            {
                PovCameraRig.apply(pov, frame, this.host.panel().getController().getEntities(), delta,
                    0, 0D, 0D, 0D, MathUtils.toDeg(BBSSettings.getFov()));
            }
            pov.apply(camera);

            return;
        }

        boolean back = mode == UIFilmController.CAMERA_MODE_THIRD_PERSON_BACK;
        Vector3f rotate = Matrices.rotation(rotation.x * (back ? 1 : -1), (back ? 0F : MathUtils.PI) - rotation.y);
        Level world = Minecraft.getInstance().level;

        HitResult result = RayTracing.rayTraceEntity(
            world,
            RayTracing.fromVector3d(position),
            RayTracing.fromVector3f(rotate),
            distance
        );

        if (result.getType() == HitResult.Type.BLOCK)
        {
            distance = (float) position.distance(result.getLocation().x, result.getLocation().y, result.getLocation().z) - 0.1F;
        }

        rotate.mul(distance);
        position.add(rotate);

        camera.position.set(position);
        camera.rotation.set(rotation.x * (back ? -1 : 1), rotation.y + (back ? 0 : MathUtils.PI), 0);
        camera.fov = BBSSettings.getFov();
    }
}
