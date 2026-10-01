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

import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> programSupplier, Consumer<Supplier<ShaderProgram>> geometry)
    {
        if (!effects.mask().enabled())
        {
            ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(programSupplier));

            return;
        }

        if (picking || effects.isNeutral() || !BBSSettings.modelColorEffectsEnabled.get() || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(programSupplier);

            return;
        }

        Supplier<ShaderProgram> supplier = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? programSupplier : BBSShaders::getModel;
        ShaderProgram shader = supplier.get();

        if (shader == null || shader.getGlRef() <= 0)
        {
            geometry.accept(programSupplier);

            return;
        }

        BBSShaders.withProgram(shader, prog ->
        {
            int normalLoc = GL20.glGetUniformLocation(prog.getGlRef(), "NormalMat");

            if (normalLoc >= 0)
            {
                /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
                float[] buffer = new float[9];

                new Matrix3f().get(buffer);
                GL30.glUniformMatrix3fv(normalLoc, false, buffer);
            }
        });

        if (!ColorMaskUniformScope.supports(shader.getGlRef()))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            geometry.accept(programSupplier);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getGlRef(), effects, rootView))
        {
            geometry.accept(supplier);
        }
    }

    private MaskedModelColorPass()
    {}
}
