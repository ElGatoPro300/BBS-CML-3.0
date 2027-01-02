package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.mixin.client.SecondaryCameraAccessor;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import org.joml.Matrix4f;

final class SceneViewCamera extends Camera
{
    private static final float NEAR = 0.05F;

    /** The projection of an orthographic view or of one that matches the camera of the game, or {@code null} for the one with perspective the game makes. */
    private Matrix4f exact;

    /** The matrix of the camera of the game, for a view that matches it. */
    private Matrix4f lensView;

    void configure(Position pose)
    {
        Minecraft client = Minecraft.getInstance();
        SecondaryCameraAccessor access = (SecondaryCameraAccessor) (Object) this;

        access.bbs$setArea(client.level);
        access.bbs$setEntity(client.player);
        access.bbs$setReady(true);
        this.setPosition(pose.point.x, pose.point.y, pose.point.z);
        /* BBS stores yaw with a 180-degree offset from Minecraft's camera. */
        this.setRotation(pose.angle.yaw - 180F, pose.angle.pitch);
    }

    /**
     * @param flat the distance of an orthographic view, 0 for one with perspective
     * @param lens the matrices to match, or {@code null}
     */
    void configure(Position pose, int width, int height, float flat, SceneViewLens lens)
    {
        this.configure(pose);
        Minecraft client = Minecraft.getInstance();
        SecondaryCameraAccessor access = (SecondaryCameraAccessor) (Object) this;
        this.rotation().rotateZ((float) Math.toRadians(-pose.angle.roll));
        this.attributeProbe().tick(client.level, this.position());
        float far = Math.max(client.options.getEffectiveRenderDistance() * 64F,
            client.options.cloudRange().get() * 16F);
        access.bbs$setFov(pose.angle.fov);
        access.bbs$setDepthFar(far);
        access.bbs$setupPerspective(NEAR, far, pose.angle.fov, width, height);
        /* FrustumIntersection expects standard OpenGL NDC, not the reverse-Z render projection. */
        Matrix4f projection;

        if (lens != null)
        {
            projection = DepthConvention.toClassic(lens.projection());
        }
        else
        {
            projection = flat > 0F
                ? FlatView.getProjection(pose.angle.fov, (float) width / height, flat, NEAR, far)
                : new Matrix4f().perspective((float) Math.toRadians(pose.angle.fov), (float) width / (float) height, NEAR, far);
        }

        this.lensView = lens == null ? null : lens.view();
        this.exact = lens != null ? lens.projection() : flat > 0F ? DepthConvention.fromClassic(projection) : null;
        access.bbs$prepareCullFrustum();

        /* The one the game makes has the shape of its window, and always perspective */
        Frustum frustum = new Frustum(this.getViewRotationMatrix(new Matrix4f()), projection);

        frustum.prepare(this.position().x, this.position().y, this.position().z);
        access.bbs$setCullFrustum(frustum);
        access.bbs$setFogType(access.bbs$calculateFogType());
    }

    @Override
    public void extractRenderState(CameraRenderState state, DeltaTracker delta)
    {
        super.extractRenderState(state, delta);

        if (this.exact != null)
        {
            state.projectionMatrix.set(this.exact);
        }
    }

    @Override
    public Matrix4f getViewRotationMatrix(Matrix4f matrix)
    {
        return this.lensView == null ? super.getViewRotationMatrix(matrix) : matrix.set(this.lensView);
    }

    @Override
    public Matrix4f getViewRotationProjectionMatrix(Matrix4f matrix)
    {
        return this.exact == null ? super.getViewRotationProjectionMatrix(matrix) : matrix.set(this.exact).mul(this.getViewRotationMatrix(new Matrix4f()));
    }
}
