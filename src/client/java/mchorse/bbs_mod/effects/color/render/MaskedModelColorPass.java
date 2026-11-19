package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL20;

import java.util.function.Consumer;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        ShaderProgramKey programKey, Consumer<ShaderProgramKey> geometry)
    {
        render(effects, picking, root, programKey, geometry, false);
    }

    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        ShaderProgramKey programKey, Consumer<ShaderProgramKey> geometry, boolean nativeProgram)
    {
        render(effects, SurfaceColor.DISABLED, 0, picking, root, programKey, geometry, nativeProgram);
    }

    public static void renderSurface(SurfaceColor surface, int mode, MatrixStack root,
        ShaderProgramKey programKey, Consumer<ShaderProgramKey> geometry)
    {
        render(new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, false, root, programKey, geometry, false);
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, boolean picking,
        MatrixStack root, ShaderProgramKey programKey, Consumer<ShaderProgramKey> geometry, boolean nativeProgram)
    {
        ShaderProgram programObj = MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(programKey);
        boolean nativeMask = nativeProgram && programObj != null && ColorMaskUniformScope.supports(programObj.getGlRef());

        if (!nativeMask && !effects.mask().enabled() && !effects.paint().mask().enabled() && mode != 2)
        {
            if (mode == 0) ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(programKey));
            else ModelColorEffectsPass.renderSurface(surface, mode, () -> geometry.accept(programKey));

            return;
        }

        if (picking || (effects.isNeutral() && surface.intensity() == 0F)
            || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(programKey);

            return;
        }

        ShaderProgramKey key = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? programKey : mode == 2 ? (surface.intensity() < 0F ? BBSShaders.SURFACE_DARKENING_KEY : BBSShaders.SURFACE_EMISSION_KEY)
                : nativeProgram ? programKey : BBSShaders.MODEL_KEY;
        ShaderProgram shader = MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(key);

        if (shader == BBSShaders.getModel())
        {
            /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
            shader.getUniform("NormalMat").set(new Matrix3f());
        }

        if (!ColorMaskUniformScope.supports(shader.getGlRef())
            || (mode != 0 && GL20.glGetUniformLocation(shader.getGlRef(), "bbsSurfaceMode") < 0))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            if (mode != 2) geometry.accept(programKey);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
        ShaderProgram previousShader = RenderSystem.getShader();

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getGlRef(), effects, rootView, surface, mode))
        {
            geometry.accept(key);
        }
        finally
        {
            RenderSystem.setShader(previousShader);
        }
    }

    private MaskedModelColorPass()
    {}
}
