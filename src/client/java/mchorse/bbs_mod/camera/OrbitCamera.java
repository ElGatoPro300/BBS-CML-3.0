package mchorse.bbs_mod.camera;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.utils.Factor;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.minecraft.client.MinecraftClient;

import org.joml.Matrix3f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3i;
import org.joml.Vector4i;

/**
 * Orbit camera class.
 *
 * This generic orbit camera class can be used in multiple ways where orbit-like
 * camera control is needed.
 */
public class OrbitCamera
{
    /** The flight keys move 5 steps per tick, so a gamepad with the stick all the way does too. */
    private static final float FLIGHT_STEPS_PER_SECOND = 100F;

    /** The turning keys turn one step per frame at 60 FPS, which are 3 frames per tick. */
    private static final float TURN_STEPS_PER_TICK = 3F;

    /** The least a tilted camera is slowed down by its pitch, so looking straight up or down doesn't spin it. */
    private static final float MIN_PITCH_SCALE = 0.25F;

    public Vector3d position = new Vector3d();
    public Vector3f rotation = new Vector3f();
    public final Factor speed = new Factor(20, 1, 40, (x) ->
    {
        if (x <= 10) return x / 100D;
        else if (x <= 20) return (x - 10) / 10D;
        else if (x <= 30) return (x - 20) / 1D;

        return (x - 30) * 10D;
    });
    public float fov;

    protected int dragging = -1;
    protected int lastX;
    protected int lastY;

    protected float low = 0.05F;
    protected float normal = 0.25F;
    protected float high = 1F;

    protected Vector3d finalPosition = new Vector3d();

    protected Vector3i velocityPosition = new Vector3i();
    protected Vector4i velocityAngle = new Vector4i();

    protected boolean fovRoll = true;

    public void setFovRoll(boolean fovRoll)
    {
        this.fovRoll = fovRoll;
    }

    public void reset()
    {
        this.velocityPosition.set(0);
        this.velocityAngle.set(0);
    }

    public void setup(Camera camera)
    {
        this.position.set(camera.position);
        this.rotation.set(camera.rotation);
        this.fov = camera.fov;
    }

    public Vector3i getVelocityPosition()
    {
        return this.velocityPosition;
    }

    public Vector4i getVelocityAngle()
    {
        return this.velocityAngle;
    }

    public int canStart(UIContext context)
    {
        if (context.mouseButton == 0)
        {
            return 0;
        }

        if (this.fovRoll)
        {
            if (context.mouseButton == 1)
            {
                return 1;
            }

            if (context.mouseButton == 2)
            {
                return 2;
            }
        }

        return -1;
    }

    public void from(Position position)
    {
        this.reset();

        this.position.set(position.point.x, position.point.y, position.point.z);
        this.rotation.set(MathUtils.toRad(position.angle.pitch), MathUtils.toRad(position.angle.yaw), MathUtils.toRad(position.angle.roll));
        this.fov = MathUtils.toRad(position.angle.fov);

        Vector3d vector = new Vector3d(this.getFinalPosition()).sub(this.position);

        this.position.sub(vector);

        vector = this.getFinalPosition();
        position.point.set(vector.x, vector.y, vector.z);
    }

    public void apply(Position position)
    {
        Vector3d vector = this.getFinalPosition();

        position.point.set(vector.x, vector.y, vector.z);
        position.angle.set(MathUtils.toDeg(this.rotation.y), MathUtils.toDeg(this.rotation.x), MathUtils.toDeg(this.rotation.z), MathUtils.toDeg(this.fov));
    }

    public void cache(int mouseX, int mouseY)
    {
        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    public void start(int mouseX, int mouseY)
    {
        this.start(0, mouseX, mouseY);
    }

    public void start(int mouseButton, int mouseX, int mouseY)
    {
        this.dragging = mouseButton;
        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    public void release()
    {
        this.dragging = -1;
    }

    /** Whether the mouse or the keys are moving the camera. */
    public boolean isMoving()
    {
        return this.isDragging() || this.velocityPosition.lengthSquared() > 0 || this.velocityAngle.lengthSquared() > 0;
    }

    public boolean isDragging()
    {
        return this.dragging >= 0;
    }

    /**
     * Calculate the final position.
     */
    public Vector3d getFinalPosition()
    {
        return this.finalPosition.set(this.position);
    }

    /**
     * Get looking direction vector.
     */
    public Vector3f getLook()
    {
        return Matrices.rotation(this.rotation.x, MathUtils.PI - this.rotation.y);
    }

    public float getAngleSpeed()
    {
        float factor = Window.isCtrlPressed() ? this.high : (Window.isAltPressed() ? this.low : this.normal);

        return 1 / 80F * BBSSettings.editorCameraAngleSpeed.get() * factor;
    }

    public float getSpeed()
    {
        float factor = Window.isCtrlPressed() ? this.high : (Window.isAltPressed() ? this.low : this.normal);

        return factor * (float) this.speed.getValue() * 0.25F * BBSSettings.editorCameraSpeed.get();
    }

    protected Vector3f rotateVector(float x, float y, float z)
    {
        Matrix3f rotation = new Matrix3f();
        Vector3f rotate = new Vector3f(x, y, z);

        rotation.rotateY(MathUtils.PI - this.rotation.y);

        if (!BBSSettings.editorHorizontalFlight.get())
        {
            rotation.rotateX(this.rotation.x);
        }

        rotation.transform(rotate);

        return rotate;
    }

    /**
     * Turns the camera by an amount measured on the screen, so a tilted camera follows the mouse as a level one
     * does. The roll stays as it is, and a level camera turns by exactly these amounts.
     *
     * @param right radians to turn towards the right side of the screen
     * @param down radians to turn towards the bottom of the screen
     */
    public void turn(float right, float down)
    {
        float sin = (float) Math.sin(this.rotation.z);
        float cos = (float) Math.cos(this.rotation.z);
        /* The yaw moves the picture less the more the camera looks up or down */
        float scale = Math.max(Math.abs((float) Math.cos(this.rotation.x)), MIN_PITCH_SCALE);
        float x = right * (float) Math.hypot(cos * scale, sin);
        float y = down * (float) Math.hypot(cos, sin * scale);

        this.rotation.y += (cos * x - sin * y) / scale;
        this.rotation.x += sin * x + cos * y;
    }

    /** The movement for the given directions of the screen: left and up are tilted with the camera. */
    protected Vector3f getMovement(float left, float up, float forward)
    {
        float sin = (float) Math.sin(this.rotation.z);
        float cos = (float) Math.cos(this.rotation.z);

        return this.rotateVector(left * cos - up * sin, 0F, forward).add(0F, left * sin + up * cos, 0F);
    }

    /**
     * Drag the mouse Should be called in rendering.
     */
    public boolean drag(int mouseX, int mouseY)
    {
        float angleFactor = this.getAngleSpeed();

        if (this.dragging == 0)
        {
            int x = mouseX - this.lastX;
            int y = mouseY - this.lastY;

            if (x != 0 || y != 0)
            {
                this.turn(x * angleFactor, y * angleFactor);

                this.lastX = mouseX;
                this.lastY = mouseY;
            }

            return true;
        }
        else if (this.fovRoll)
        {
            if (this.dragging == 1)
            {
                int x = mouseX - this.lastX;

                if (x != 0)
                {
                    this.rotation.z += x * angleFactor;

                    this.lastX = mouseX;
                    this.lastY = mouseY;
                }

                return true;
            }
            else if (this.dragging == 2)
            {
                int y = mouseY - this.lastY;

                if (y != 0)
                {
                    this.fov += y * angleFactor;

                    this.lastX = mouseX;
                    this.lastY = mouseY;
                }

                return true;
            }
        }

        return false;
    }

    public boolean scroll(int scroll)
    {
        int factor = this.speed.getX();

        this.speed.addX(scroll);

        return this.speed.getX() != factor;
    }

    public boolean keyPressed(UIContext context)
    {
        int x = this.getFactor(context, Keys.FLIGHT_LEFT, Keys.FLIGHT_RIGHT, this.velocityPosition.x);
        int y = this.getFactor(context, Keys.FLIGHT_UP, Keys.FLIGHT_DOWN, this.velocityPosition.y);
        int z = this.getFactor(context, Keys.FLIGHT_FORWARD, Keys.FLIGHT_BACKWARD, this.velocityPosition.z);

        int pitch = this.getFactor(context, Keys.FLIGHT_TILT_UP, Keys.FLIGHT_TILT_DOWN, this.velocityAngle.x);
        int yaw = this.getFactor(context, Keys.FLIGHT_PAN_LEFT, Keys.FLIGHT_PAN_RIGHT, this.velocityAngle.y);
        boolean changed = x != this.velocityPosition.x || y != this.velocityPosition.y || z != this.velocityPosition.z || pitch != this.velocityAngle.x || yaw != this.velocityAngle.y;

        this.velocityPosition.set(x, y, z);
        this.velocityAngle.x = pitch;
        this.velocityAngle.y = yaw;

        return changed;
    }

    protected int getFactor(UIContext context, KeyCombo positive, KeyCombo negative, int x)
    {
        if (context.isPressed(positive.getMainKey()))
        {
            x = 1;
        }
        else if (context.isPressed(negative.getMainKey()))
        {
            x = -1;
        }
        else if (
            (context.isReleased(positive.getMainKey()) && x > 0) ||
            (context.isReleased(negative.getMainKey()) && x < 0)
        ) {
            x = 0;
        }

        return x;
    }

    protected int getFactor(UIContext context, int positive, int negative, int x)
    {
        if (context.isPressed(positive))
        {
            x = 1;
        }
        else if (context.isPressed(negative))
        {
            x = -1;
        }
        else if ((context.isReleased(positive) && x > 0) || (context.isReleased(negative) && x < 0))
        {
            x = 0;
        }

        return x;
    }

    /**
     * Moves and turns the camera by a gamepad, in the same directions as the flight keys.
     *
     * @param yaw radians to turn, same for {@code pitch}
     * @param delta seconds since the last frame
     */
    public void fly(float left, float up, float forward, float yaw, float pitch, float delta)
    {
        this.position.add(this.getMovement(left, up, forward).mul(this.getSpeed() * delta * FLIGHT_STEPS_PER_SECOND));
        this.turn(yaw, pitch);
    }

    public boolean update(UIContext context)
    {
        if (context.isFocused())
        {
            return false;
        }

        boolean changed = false;
        float lastFrameDuration = MinecraftClient.getInstance().getRenderTickCounter().getLastFrameDuration();

        if (this.velocityPosition.lengthSquared() > 0)
        {
            this.position.add(this.getMovement(this.velocityPosition.x, this.velocityPosition.y, this.velocityPosition.z)
                .mul(this.getSpeed() * lastFrameDuration * 5F));

            changed = true;
        }

        if (this.velocityAngle.lengthSquared() > 0)
        {
            float angleSpeed = -this.getAngleSpeed() * (this.getSpeed() * (1F / this.normal)) * lastFrameDuration * TURN_STEPS_PER_TICK;

            this.turn(this.velocityAngle.y * angleSpeed, this.velocityAngle.x * angleSpeed);

            changed = true;
        }

        return changed;
    }
}
