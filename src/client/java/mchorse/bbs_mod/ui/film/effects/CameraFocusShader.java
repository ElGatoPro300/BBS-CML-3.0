package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.CameraLens;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.function.Supplier;

/** Blurs what a real lens would leave out of focus, with distances in blocks. */
public class CameraFocusShader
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

    /** The projection the depth of the scene was drawn with. */
    private final Matrix4f projection = new Matrix4f();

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

    /** Keeps the projection of the scene, while it is still the one in use. */
    public void captureProjection()
    {
        this.projection.set(RenderSystem.getProjectionMatrix());
    }

    public boolean apply(Map<String, Double> values, int depth, Supplier<Texture> screenCapture)
    {
        boolean perspective = this.projection.m23() < 0F && this.projection.m32() < 0F && this.projection.m11() > 0F;

        if (depth <= 0 || !perspective || !CameraFocus.isActive(values))
        {
            return false;
        }

        this.init();

        if (this.failed)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        int w = Math.max(1, fb.textureWidth);
        int h = Math.max(1, fb.textureHeight);
        Camera camera = mc.gameRenderer.getCamera();
        double distance = CameraFocus.getDistance(values, camera.getPos().x, camera.getPos().y, camera.getPos().z, camera.getHorizontalPlane());

        /* The picture may be stretched to the buffer, its shape is the one of the projection */
        float aspect = this.projection.m11() / this.projection.m00();
        float sensor = (float) CameraFocus.get(values, EffectsClip.FOCUS_SENSOR);
        float fov = (float) Math.toDegrees(2D * Math.atan(1D / this.projection.m11()));
        float focalLength = CameraLens.toFocalLength(fov, sensor, aspect);
        float aperture = CameraLens.getAperture(focalLength, CameraLens.getSensorHeight(sensor, aspect), (float) CameraFocus.get(values, EffectsClip.FOCUS_FSTOP));

        Texture screen = screenCapture.get();

        GlStateManager._glUseProgram(this.program);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        screen.bind();
        GL20.glUniform1i(this.uSampler, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depth);
        GL20.glUniform1i(this.uDepthSampler, 1);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform2f(this.uTexelSize, 1F / w, 1F / h);
        GL20.glUniform2f(this.uProjection, this.projection.m22(), this.projection.m32());
        GL20.glUniform1f(this.uStrength, (float) Math.min(1D, CameraFocus.get(values, EffectsClip.FOCUS_STRENGTH)));
        GL20.glUniform1f(this.uDistance, (float) distance);
        GL20.glUniform1f(this.uSharp, (float) CameraFocus.get(values, EffectsClip.FOCUS_SHARP));
        GL20.glUniform1f(this.uAutofocus, (float) CameraFocus.getAutofocus(values));
        GL20.glUniform1f(this.uFocalLength, focalLength / BLOCK);
        GL20.glUniform1f(this.uAperture, aperture / BLOCK);

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, screen);

        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);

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
