package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/** Blurs what a real lens would leave out of focus, with distances in blocks. */
public class CameraFocusShader
{
    private static final float BLOCK = 1000F;

    /** The projection the depth of the scene was drawn with. */
    private final Matrix4f projection = new Matrix4f();

    /** Keeps the projection of the scene, while it is still the one in use. */
    public void captureProjection()
    {
        this.projection.set(BBSRendering.getProjectionMatrix());
    }

    public boolean apply(Map<String, Double> values, int depth, Supplier<Texture> screenCapture)
    {
        boolean perspective = this.projection.m23() < 0F && this.projection.m32() > 0F && this.projection.m11() > 0F;

        if (depth <= 0 || !perspective || !CameraFocus.isActive(values) || PostProcessPipelines.cameraFocusPipeline == null)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int w = Math.max(1, fb.width);
        int h = Math.max(1, fb.height);
        Camera camera = mc.gameRenderer.mainCamera();
        double distance = CameraFocus.getDistance(values, camera.position().x, camera.position().y, camera.position().z, new Vector3f(camera.forwardVector()));

        /* The picture may be stretched to the buffer, its shape is the one of the projection */
        float aspect = this.projection.m11() / this.projection.m00();
        float sensor = (float) CameraFocus.get(values, EffectsClip.FOCUS_SENSOR);
        float fov = (float) Math.toDegrees(2D * Math.atan(1D / this.projection.m11()));
        float focalLength = CameraLens.toFocalLength(fov, sensor, aspect);
        float aperture = CameraLens.getAperture(focalLength, CameraLens.getSensorHeight(sensor, aspect), (float) CameraFocus.get(values, EffectsClip.FOCUS_FSTOP));

        Vector2f terms = DepthConvention.distanceTerms(this.projection);
        Texture screen = screenCapture.get();

        UniformBlock block = PostProcessPipelines.CAMERA_FOCUS;

        block.set("u_texelSize", 1F / w, 1F / h);
        block.set("u_projection", terms.x, terms.y);
        block.set("u_strength", (float) Math.min(1D, CameraFocus.get(values, EffectsClip.FOCUS_STRENGTH)));
        block.set("u_distance", (float) distance);
        block.set("u_autofocus", (float) CameraFocus.getAutofocus(values));
        block.set("u_focalLength", focalLength / BLOCK);
        block.set("u_aperture", aperture / BLOCK);

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.cameraFocusPipeline, screen.id, depth, 0);

        return true;
    }

    public void delete()
    {}
}
