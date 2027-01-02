package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;
import mchorse.bbs_mod.platform.Cameras;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/** Blurs what a real lens would leave out of focus, with distances in blocks. */
final class CameraFocusShader
{
    private static final float BLOCK = 1000F;

    private final SceneProjection scene;

    CameraFocusShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    public boolean apply(Map<String, Double> values, int depth, Supplier<Texture> screenCapture)
    {
        Matrix4f projection = this.scene.get();

        if (depth <= 0 || !this.scene.isPerspective() || !CameraFocus.isActive(values) || PostProcessPipelines.cameraFocusPipeline == null)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.getMainRenderTarget();
        int w = Math.max(1, fb.width);
        int h = Math.max(1, fb.height);
        Camera camera = mc.gameRenderer.getMainCamera();
        double distance = CameraFocus.getDistance(values, Cameras.position(camera).x, Cameras.position(camera).y, Cameras.position(camera).z, Cameras.forward(camera));

        /* The picture may be stretched to the buffer, its shape is the one of the projection */
        float aspect = projection.m11() / projection.m00();
        float sensor = (float) CameraFocus.get(values, EffectsClip.FOCUS_SENSOR);
        float fov = (float) Math.toDegrees(2D * Math.atan(1D / projection.m11()));
        float focalLength = CameraLens.toFocalLength(fov, sensor, aspect);
        float aperture = CameraLens.getAperture(focalLength, CameraLens.getSensorHeight(sensor, aspect), (float) CameraFocus.get(values, EffectsClip.FOCUS_FSTOP));

        Texture screen = screenCapture.get();

        UniformBlock block = PostProcessPipelines.CAMERA_FOCUS;

        block.set("u_texelSize", 1F / w, 1F / h);
        this.scene.setDepth(block);
        block.set("u_strength", (float) Math.min(1D, CameraFocus.get(values, EffectsClip.FOCUS_STRENGTH)));
        block.set("u_distance", (float) distance);
        block.set("u_sharp", (float) CameraFocus.get(values, EffectsClip.FOCUS_SHARP));
        block.set("u_autofocus", (float) CameraFocus.getAutofocus(values));
        block.set("u_focalLength", focalLength / BLOCK);
        block.set("u_aperture", aperture / BLOCK);

        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.cameraFocusPipeline, screen.id, depth, 0);

        return true;
    }

    public void delete()
    {}
}
