package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.ShaderProgramKey;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Consumer;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        ShaderProgramKey programKey, Consumer<ShaderProgramKey> geometry)
    {
        if (!effects.mask().enabled())
        {
            ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(programKey));

            return;
        }

        if (picking || effects.isNeutral() || !BBSSettings.modelColorEffectsEnabled.get() || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(programKey);

            return;
        }

        ShaderProgramKey key = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? programKey : BBSShaders.MODEL_KEY;
        ShaderProgram shader = MinecraftClient.getInstance().getShaderLoader().getOrCreateProgram(key);

        if (key == BBSShaders.MODEL_KEY)
        {
            /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
            shader.getUniform("NormalMat").set(new Matrix3f());
        }

        if (!ColorMaskUniformScope.supports(shader.getGlRef()))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            geometry.accept(programKey);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
        ShaderProgram previousShader = RenderSystem.getShader();

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getGlRef(), effects, rootView))
        {
            geometry.accept(key);
        }
        finally
        {
            if (previousShader != null)
            {
                RenderSystem.setShader(previousShader);
            }
        }
    }

    private MaskedModelColorPass()
    {}
}
