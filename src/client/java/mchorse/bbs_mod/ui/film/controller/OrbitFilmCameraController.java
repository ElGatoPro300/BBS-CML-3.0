package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.KeyAction;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.joml.Vectors;

import org.joml.Intersectionf;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;

import java.util.HashMap;
import java.util.Map;

public class OrbitFilmCameraController implements ICameraController
{
    /** The flight keys move one step per frame here, so this is their speed at 60 FPS. */
    private static final float FLIGHT_STEPS_PER_SECOND = 60F;

    private UIFilmController controller;

    public boolean enabled;

    private boolean orbiting;
    private Vector2f rotation = new Vector2f();
    private Vector2i last = new Vector2i();
    private Vector3f position = new Vector3f();

    private float distance;
    private float offsetY;
    private boolean center;

    protected Vector3i velocityPosition = new Vector3i();
    private final Map<String, OrbitState> replayStates = new HashMap<>();

    /* The camera glides from where it was to the orbit pose when the replay changes. The target is
     * the live pose, so it keeps up with the actor while the glide goes on. */
    private boolean animating;
    private long animationStart;
    private final Vector3d animationFromPosition = new Vector3d();
    private final Vector3f animationFromRotation = new Vector3f();

    public OrbitFilmCameraController(UIFilmController controller)
    {
        this.controller = controller;
        this.reset();
    }

    public void start(UIContext context)
    {
        if (this.animating || !this.canStartMouseOrbit(context))
        {
            return;
        }

        if (!BBSSettings.editorOrbitMovementRequiresFlight.get() && !this.controller.panel.isFlying())
        {
            if (context.mouseButton != 2)
            {
                return;
            }
        }
        else if (this.controller.panel.isFlying())
        {
            if (context.mouseButton != 0 && !(context.mouseButton == 2 && Window.isKeyPressed(Keys.FLIGHT_ORBIT.getMainKey())))
            {
                return;
            }
        }
        else
        {
            if (context.mouseButton != 2 || !Window.isKeyPressed(Keys.FLIGHT_ORBIT.getMainKey()))
            {
                return;
            }
        }

        this.center = Window.isKeyPressed(Keys.FLIGHT_ORBIT.getMainKey());
        this.orbiting = true;
        this.last.set(context.mouseX, context.mouseY);

        if (this.center)
        {
            Vector3f rayDirection = this.rotateVector(0F, 0F, -1F, this.rotation.y, this.rotation.x, false);
            Vector3f normal = Vectors.TEMP_3F.set(rayDirection).mul(-1F, 0F, -1F).normalize();

            float t = Intersectionf.intersectRayPlane(this.position, rayDirection, new Vector3f(0, this.offsetY, 0), normal, 0.0001F);
            Vector3f p = new Vector3f(rayDirection).mul(t).add(this.position);

            p.x = 0;
            p.z = 0;

            this.distance = this.position.distance(p);
            this.offsetY = p.y;
        }
    }

    public void stop()
    {
        if (this.center)
        {
            this.position.set(this.rotateVector(0F, 0F, 1F, this.rotation.y, this.rotation.x, false).mul(this.distance));
            this.position.add(0, this.offsetY, 0);
        }

        this.orbiting = false;
        this.center = false;
    }

    public boolean keyPressed(UIContext context, Area area)
    {
        if (!this.enabled || context.isFocused())
        {
            return false;
        }

		if (area.isInside(context) || this.controller.panel.getFlightLook().isCapturing()
            || (!this.velocityPosition.equals(0, 0, 0) && context.getKeyAction() == KeyAction.RELEASED))
		{
			if (BBSSettings.editorOrbitMovementRequiresFlight.get() && !this.controller.panel.isFlying())
			{
				return false;
			}

            /* Keys follow the same gate as the mouse, so they do not move the camera from outside the viewport */
            if (!this.isInsideOrbitViewport(context) && this.velocityPosition.equals(0, 0, 0))
            {
                return false;
            }

			int x = this.getFactor(context, Keys.FLIGHT_LEFT, Keys.FLIGHT_RIGHT, this.velocityPosition.x);
            int y = this.getFactor(context, Keys.FLIGHT_UP, Keys.FLIGHT_DOWN, this.velocityPosition.y);
            int z = this.getFactor(context, Keys.FLIGHT_FORWARD, Keys.FLIGHT_BACKWARD, this.velocityPosition.z);
            boolean changed = x != this.velocityPosition.x || y != this.velocityPosition.y || z != this.velocityPosition.z;

            this.velocityPosition.set(x, y, z);

            return changed;
        }

        return false;
    }

    protected int getFactor(UIContext context, KeyCombo positive, KeyCombo negative, int x)
    {
        if (context.isPressed(positive.getMainKey()))
        {
            return 1;
        }
        else if (context.isPressed(negative.getMainKey()))
        {
            return -1;
        }
        else if (
            (context.isReleased(positive.getMainKey()) && x > 0) ||
            (context.isReleased(negative.getMainKey()) && x < 0)
        ) {
            return 0;
        }

        return x;
    }

    public void handleOrbiting(UIContext context)
    {
        if (this.orbiting)
        {
            int x = context.mouseX;
            int y = context.mouseY;

            this.rotation.add(
                -(y - this.last.y) * this.controller.panel.dashboard.orbit.getAngleSpeed(),
                -(x - this.last.x) * this.controller.panel.dashboard.orbit.getAngleSpeed()
            );

            this.last.set(x, y);
        }
    }

    public void look(float deltaX, float deltaY)
    {
        float speed = this.controller.panel.dashboard.orbit.getAngleSpeed();

        this.rotation.add(-deltaY * speed, -deltaX * speed);
    }

    /** Same as {@link mchorse.bbs_mod.camera.OrbitCamera#fly}, around the actor. */
    public void fly(float left, float up, float forward, float yaw, float pitch, float delta)
    {
        if (!this.enabled || this.center)
        {
            return;
        }

        this.position.add(this.rotateVector(-left, up, -forward, this.rotation.y, this.rotation.x).mul(this.getSpeed() * delta * FLIGHT_STEPS_PER_SECOND));
        this.rotation.add(-pitch, -yaw);
    }

    public void clearMovement()
    {
        this.stop();
        this.velocityPosition.set(0);
    }

    public boolean update(UIContext context)
    {
        if (!this.enabled || context.isFocused())
        {
            return false;
        }

		if (BBSSettings.editorOrbitMovementRequiresFlight.get() && !this.controller.panel.isFlying())
		{
			this.velocityPosition.set(0, 0, 0);

			return false;
		}

		boolean changed = false;

		if (this.velocityPosition.lengthSquared() > 0 && !this.center)
        {
            this.position.add(this.rotateVector(-this.velocityPosition.x, this.velocityPosition.y, -this.velocityPosition.z, this.rotation.y, this.rotation.x).mul(this.getSpeed()));

            changed = true;
        }
        else if (this.center)
        {
            this.position.set(this.rotateVector(0F, 0F, 1F, this.rotation.y, this.rotation.x).mul(this.distance));
            this.position.add(0, this.offsetY, 0);
        }

        return changed;
    }

    protected float getSpeed()
    {
        return this.controller.panel.dashboard.orbit.getSpeed();
    }

    protected Vector3f rotateVector(float x, float y, float z, float yaw, float pitch)
    {
        return this.rotateVector(x, y, z, yaw, pitch, BBSSettings.editorHorizontalFlight.get());
    }

    protected Vector3f rotateVector(float x, float y, float z, float yaw, float pitch, boolean horizontal)
    {
        Matrix3f rotation = new Matrix3f();
        Vector3f rotate = new Vector3f(x, y, z);

        rotation.rotateY(yaw);

        if (!horizontal)
        {
            rotation.rotateX(pitch);
        }

        rotation.transform(rotate);

        return rotate;
    }

    @Override
    public void setup(Camera camera, float transition)
    {
        IEntity entity = this.controller.getOrbitEntity();

        if (entity != null)
        {
            float renderYaw = MathUtils.toRad(-Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), transition) + 180F);
            Vector3f offset = this.rotateVector(this.position.x, this.position.y, this.position.z, renderYaw, 0F);

            if (this.center)
            {
                offset = this.rotateVector(0F, 0F, 1F, this.rotation.y + renderYaw, this.rotation.x, false).mul(this.distance);
                offset.add(0, this.offsetY, 0);
            }

            Form form = entity.getForm();
            double h = entity.getPickingHitbox().h / 2;
            double x = Lerps.lerp(entity.getPrevX(), entity.getX(), transition);
            double y = Lerps.lerp(entity.getPrevY(), entity.getY(), transition) + h;
            double z = Lerps.lerp(entity.getPrevZ(), entity.getZ(), transition);

            if (form != null)
            {
                MatrixCache map = FormUtilsClient.collectMatrices(form, entity, transition);
                String group = "anchor";

                if (form instanceof ModelForm modelForm)
                {
                    ModelInstance model = ModelFormRenderer.getModel(modelForm);

                    if (model != null)
                    {
                        String anchor = model.getAnchor();

                        group = anchor.isEmpty() ? group : anchor;
                    }
                }

                Matrix4f anchor = map.get(group).matrix();

                if (anchor != null)
                {
                    Anchor v = form.anchor.get();
                    Matrix4f defaultMatrix = BaseFilmController.getMatrixForRenderWithRotation(entity, x, y, z, transition);
                    Pair<Matrix4f, Float> totalMatrix = BaseFilmController.getTotalMatrix(this.controller.getEntities(), v, defaultMatrix, x, y, z, transition, 0);

                    if (totalMatrix.a != null)
                    {
                        defaultMatrix = totalMatrix.a;
                    }

                    defaultMatrix.mul(anchor);

                    Vector3f translate = defaultMatrix.getTranslation(Vectors.TEMP_3F);

                    x += translate.x;
                    y += translate.y;
                    z += translate.z;
                }
            }

            camera.position.set(x, y, z);
            camera.position.add(offset);
            camera.rotation.set(-this.rotation.x, -(this.rotation.y + renderYaw), 0);

            this.applyAnimation(camera);
        }
    }

    /** Starts the glide from the camera as it was, if smooth transitions are on. */
    public void animateFrom(Camera from)
    {
        this.animating = false;

        if (from == null || !BBSSettings.editorOrbitSmoothTransition.get())
        {
            return;
        }

        this.animationFromPosition.set(from.position);
        this.animationFromRotation.set(from.rotation);
        this.animationStart = System.nanoTime();
        this.animating = true;
        this.orbiting = false;
        this.center = false;
    }

    private void applyAnimation(Camera camera)
    {
        if (!this.animating)
        {
            return;
        }

        float duration = Math.max(0.1F, BBSSettings.editorOrbitTransitionDuration.get());
        float progress = (System.nanoTime() - this.animationStart) / 1.0e9F / duration;

        if (progress >= 1F)
        {
            this.animating = false;

            return;
        }

        float t = progress * progress * (3F - 2F * progress);

        camera.position.x = Lerps.lerp(this.animationFromPosition.x, camera.position.x, t);
        camera.position.y = Lerps.lerp(this.animationFromPosition.y, camera.position.y, t);
        camera.position.z = Lerps.lerp(this.animationFromPosition.z, camera.position.z, t);
        camera.rotation.x = Lerps.lerp(this.animationFromRotation.x, camera.rotation.x, t);
        camera.rotation.y = this.lerpAngle(this.animationFromRotation.y, camera.rotation.y, t);
        camera.rotation.z = Lerps.lerp(this.animationFromRotation.z, camera.rotation.z, t);
    }

    /** The shortest way round between two angles in radians. */
    private float lerpAngle(float from, float to, float t)
    {
        float diff = to - from;

        while (diff > MathUtils.PI)
        {
            diff -= MathUtils.PI * 2F;
        }

        while (diff < -MathUtils.PI)
        {
            diff += MathUtils.PI * 2F;
        }

        return from + diff * t;
    }

    /** With Restrict on, a mouse orbit only starts inside the 3D viewport; one already going may leave it. */
    private boolean canStartMouseOrbit(UIContext context)
    {
        return !BBSSettings.editorOrbitRestrictToViewport.get() || this.isInsideOrbitViewport(context);
    }

    private boolean isInsideOrbitViewport(UIContext context)
    {
        if (!BBSSettings.editorOrbitRestrictToViewport.get())
        {
            return true;
        }

        Area viewport = this.controller.panel.preview.getViewport();

        return viewport != null && viewport.isInside(context);
    }

    @Override
    public int getPriority()
    {
        return 20;
    }

    public void saveReplayState(Replay replay)
    {
        if (replay == null)
        {
            return;
        }

        this.replayStates.put(replay.getId(), new OrbitState(this.position, this.rotation, this.distance, this.offsetY, this.center));
    }

    public void restoreReplayState(Replay replay, boolean resetIfMissing)
    {
        if (replay == null)
        {
            if (resetIfMissing)
            {
                this.reset();
            }

            return;
        }

        OrbitState state = this.replayStates.get(replay.getId());

        if (state == null)
        {
            if (resetIfMissing)
            {
                this.reset();
            }

            return;
        }

        this.position.set(state.position);
        this.rotation.set(state.rotation);
        this.distance = state.distance;
        this.offsetY = state.offsetY;
        this.center = state.center;
    }

    public void clearReplayStates()
    {
        this.replayStates.clear();
    }

    public void reset()
    {
        this.position.set(0F, 0F, -4F);
        this.rotation.set(0F, Math.PI);
        this.distance = this.position.length();
        this.offsetY = 0F;
        this.center = false;
    }

    private record OrbitState(Vector3f position, Vector2f rotation, float distance, float offsetY, boolean center)
    {
        private OrbitState(Vector3f position, Vector2f rotation, float distance, float offsetY, boolean center)
        {
            this.position = new Vector3f(position);
            this.rotation = new Vector2f(rotation);
            this.distance = distance;
            this.offsetY = offsetY;
            this.center = center;
        }
    }
}
