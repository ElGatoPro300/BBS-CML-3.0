package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.CameraOrientation;
import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Moves a view around the point it looks at, as 3D editors do: orbit, pan, zoom, the views along the axes and
 * framing something. The point is only kept as a distance in front of the view, so flying takes it along.
 */
public final class ViewNavigator
{
    /** The axes a view can look along. */
    public enum Side
    {
        FRONT(0F, 0F), BACK(180F, 0F), RIGHT(-90F, 0F), LEFT(90F, 0F), TOP(0F, 90F), BOTTOM(0F, -90F);

        private final float yaw;
        private final float pitch;

        Side(float yaw, float pitch)
        {
            this.yaw = MathUtils.toRad(yaw);
            this.pitch = MathUtils.toRad(pitch);
        }
    }

    private enum Drag
    {
        ORBIT, PAN, ZOOM
    }

    private static final float DEFAULT_DISTANCE = 5F;
    private static final float MIN_DISTANCE = 0.1F;
    private static final float MAX_DISTANCE = 2000F;
    /** How much closer a step of the wheel gets. */
    private static final float WHEEL_STEP = 1.2F;
    /** How many times farther a drag as tall as the view gets. */
    private static final float ZOOM_PER_HEIGHT = 8F;
    /** The room around something that is framed. */
    private static final float FRAME_MARGIN = 1.5F;
    /** How long the view counts as moving after a step of the wheel or a key, in milliseconds. */
    private static final long SETTLE = 250L;

    private Drag drag;
    private int lastX;
    private int lastY;
    private float distance = DEFAULT_DISTANCE;
    private long movedAt;

    public void start(int mouseX, int mouseY)
    {
        this.drag = Window.isShiftPressed() ? Drag.PAN : (Window.isCtrlPressed() ? Drag.ZOOM : Drag.ORBIT);
        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    public void stop()
    {
        this.drag = null;
    }

    public boolean isDragging()
    {
        return this.drag != null;
    }

    public boolean isMoving()
    {
        return this.isDragging() || System.currentTimeMillis() - this.movedAt < SETTLE;
    }

    /** Whether the mouse moved since the last {@link #drag}. */
    public boolean hasDragged(int mouseX, int mouseY)
    {
        return this.isDragging() && (mouseX != this.lastX || mouseY != this.lastY);
    }

    /** How far in front of the view the point it moves around is. */
    public float getDistance()
    {
        return this.distance;
    }

    /** Follows the mouse, which should be called every frame. */
    public void drag(OrbitCamera camera, int mouseX, int mouseY, int height)
    {
        if (!this.hasDragged(mouseX, mouseY))
        {
            return;
        }

        float x = (mouseX - this.lastX) / (float) Math.max(1, height);
        float y = (mouseY - this.lastY) / (float) Math.max(1, height);

        this.lastX = mouseX;
        this.lastY = mouseY;

        switch (this.drag)
        {
            case ORBIT -> this.orbit(camera, x * MathUtils.PI, y * MathUtils.PI);
            case PAN -> this.pan(camera, x, y);
            case ZOOM -> this.zoom(camera, (float) Math.pow(ZOOM_PER_HEIGHT, y));
        }
    }

    public void scroll(OrbitCamera camera, float steps)
    {
        this.zoom(camera, (float) Math.pow(WHEEL_STEP, -steps));
        this.touch();
    }

    public void look(OrbitCamera camera, Side side)
    {
        Vector3d pivot = this.getPivot(camera);

        camera.rotation.set(side.pitch, side.yaw, 0F);
        this.placeAround(camera, pivot);
        this.touch();
    }

    /** Puts the point in the middle of the view, from as far as something of that radius needs to fit. */
    public void frame(OrbitCamera camera, Vector3d point, float radius, float aspect)
    {
        double half = Math.tan(camera.fov / 2D) * Math.min(1F, aspect);

        this.distance = MathUtils.clamp((float) (radius * FRAME_MARGIN / Math.max(half, 0.001D)), MIN_DISTANCE, MAX_DISTANCE);
        this.placeAround(camera, point);
        this.touch();
    }

    private void touch()
    {
        this.movedAt = System.currentTimeMillis();
    }

    private void orbit(OrbitCamera camera, float right, float down)
    {
        Vector3d pivot = this.getPivot(camera);
        float limit = Math.max(MathUtils.PI / 2F, Math.abs(camera.rotation.x));

        camera.turn(right, down);
        camera.rotation.x = MathUtils.clamp(camera.rotation.x, -limit, limit);
        this.placeAround(camera, pivot);
    }

    /** Drags the point by a part of the height of the view, so it stays under the mouse. */
    private void pan(OrbitCamera camera, float x, float y)
    {
        float height = 2F * this.distance * (float) Math.tan(camera.fov / 2F);

        camera.position.add(axis(camera, -x * height, y * height, 0F));
    }

    private void zoom(OrbitCamera camera, float factor)
    {
        Vector3d pivot = this.getPivot(camera);

        this.distance = MathUtils.clamp(this.distance * factor, MIN_DISTANCE, MAX_DISTANCE);
        this.placeAround(camera, pivot);
    }

    private Vector3d getPivot(OrbitCamera camera)
    {
        return new Vector3d(camera.position).add(axis(camera, 0F, 0F, -this.distance));
    }

    private void placeAround(OrbitCamera camera, Vector3d pivot)
    {
        camera.position.set(pivot).add(axis(camera, 0F, 0F, this.distance));
    }

    /** From right, up and back of the view to the world. */
    private static Vector3f axis(OrbitCamera camera, float x, float y, float z)
    {
        Angle angle = new Angle(MathUtils.toDeg(camera.rotation.y), MathUtils.toDeg(camera.rotation.x), MathUtils.toDeg(camera.rotation.z), 0F);

        return CameraOrientation.rotation(angle).transform(new Vector3f(x, y, z));
    }
}
