package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        if (!effects.mask().enabled())
        {
            ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(program));

            return;
        }

        if (picking || effects.isNeutral() || !BBSSettings.modelColorEffectsEnabled.get() || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(program);

            return;
        }

        ShaderProgram shader = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? program.get() : BBSShaders.getModel();

        if (shader == BBSShaders.getModel())
        {
            /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
            shader.getUniform("NormalMat").set(new Matrix3f());
        }

        if (!ColorMaskUniformScope.supports(shader.getGlRef()))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            geometry.accept(program);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
        ShaderProgram previousShader = RenderSystem.getShader();

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getGlRef(), effects, rootView))
        {
            geometry.accept(() -> shader);
        }
        finally
        {
            RenderSystem.setShader(() -> previousShader);
        }
    }

    private MaskedModelColorPass()
    {}
}
