package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.function.Supplier;

/** Blurs what a real lens would leave out of focus, with distances in blocks. */
final class CameraFocusShader
{
    private static final float BLOCK = 1000F;

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private int uSampler;
    private int uDepthSampler;
    private int uTexelSize;
    private int uProjection;
    private int uStrength;
    private int uDistance;
    private int uSharp;
    private int uAutofocus;
    private int uFocalLength;
    private int uAperture;

    private final SceneProjection scene;

    CameraFocusShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "camera_focus.fsh");

        if (this.program == 0)
        {
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uDepthSampler = GL20.glGetUniformLocation(this.program, "u_depthSampler");
        this.uTexelSize = GL20.glGetUniformLocation(this.program, "u_texelSize");
        this.uProjection = GL20.glGetUniformLocation(this.program, "u_projection");
        this.uStrength = GL20.glGetUniformLocation(this.program, "u_strength");
        this.uDistance = GL20.glGetUniformLocation(this.program, "u_distance");
        this.uSharp = GL20.glGetUniformLocation(this.program, "u_sharp");
        this.uAutofocus = GL20.glGetUniformLocation(this.program, "u_autofocus");
        this.uFocalLength = GL20.glGetUniformLocation(this.program, "u_focalLength");
        this.uAperture = GL20.glGetUniformLocation(this.program, "u_aperture");

        int[] quad = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quad[0];
        this.vbo = quad[1];
        this.initialized = true;
    }

    public boolean apply(Map<String, Double> values, int depth, Supplier<Texture> screenCapture)
    {
        Matrix4f projection = this.scene.get();

        if (depth <= 0 || !this.scene.isPerspective() || !CameraFocus.isActive(values))
        {
            return false;
        }

        this.init();

        if (this.failed)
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
        float aspect = projection.m11() / projection.m00();
        float sensor = (float) CameraFocus.get(values, EffectsClip.FOCUS_SENSOR);
        float fov = (float) Math.toDegrees(2D * Math.atan(1D / projection.m11()));
        float focalLength = CameraLens.toFocalLength(fov, sensor, aspect);
        float aperture = CameraLens.getAperture(focalLength, CameraLens.getSensorHeight(sensor, aspect), (float) CameraFocus.get(values, EffectsClip.FOCUS_FSTOP));

        Texture screen = screenCapture.get();

        GlStateManager._glUseProgram(this.program);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        screen.bind();
        GL20.glUniform1i(this.uSampler, 0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
        GL20.glUniform1i(this.uDepthSampler, 1);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform2f(this.uTexelSize, 1F / w, 1F / h);
        this.scene.uploadDepth(this.uProjection);
        GL20.glUniform1f(this.uStrength, (float) Math.min(1D, CameraFocus.get(values, EffectsClip.FOCUS_STRENGTH)));
        GL20.glUniform1f(this.uDistance, (float) distance);
        GL20.glUniform1f(this.uSharp, (float) CameraFocus.get(values, EffectsClip.FOCUS_SHARP));
        GL20.glUniform1f(this.uAutofocus, (float) CameraFocus.getAutofocus(values));
        GL20.glUniform1f(this.uFocalLength, focalLength / BLOCK);
        GL20.glUniform1f(this.uAperture, aperture / BLOCK);

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, screen);

        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        return true;
    }

    public void delete()
    {
        if (this.program != 0)
        {
            GL20.glDeleteProgram(this.program);
        }
        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
        }
        if (this.vbo != 0)
        {
            GL15.glDeleteBuffers(this.vbo);
        }

        this.program = this.vao = this.vbo = 0;
        this.initialized = this.failed = false;
    }
}
