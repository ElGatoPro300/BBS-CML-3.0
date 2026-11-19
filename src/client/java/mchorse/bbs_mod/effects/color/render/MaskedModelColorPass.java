package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, PoseStack root,
        Supplier<GlProgram> programSupplier, Consumer<Supplier<GlProgram>> geometry)
    {
        render(effects, picking, root, programSupplier, geometry, false);
    }

    public static void render(ColorEffects effects, boolean picking, PoseStack root,
        Supplier<GlProgram> programSupplier, Consumer<Supplier<GlProgram>> geometry, boolean nativeProgram)
    {
        render(effects, SurfaceColor.DISABLED, 0, picking, root, programSupplier, geometry, nativeProgram);
    }

    public static void renderSurface(SurfaceColor surface, int mode, PoseStack root,
        Supplier<GlProgram> programSupplier, Consumer<Supplier<GlProgram>> geometry)
    {
        render(new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, false, root, programSupplier, geometry, false);
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, boolean picking,
        PoseStack root, Supplier<GlProgram> programSupplier, Consumer<Supplier<GlProgram>> geometry, boolean nativeProgram)
    {
        GlProgram programObj = programSupplier == null ? null : programSupplier.get();
        boolean nativeMask = nativeProgram && programObj != null && ColorMaskUniformScope.supports(programObj.getProgramId());

        if (!nativeMask && !effects.mask().enabled() && !effects.paint().mask().enabled() && mode != 2)
        {
            if (mode == 0) ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(programSupplier));
            else ModelColorEffectsPass.renderSurface(surface, mode, () -> geometry.accept(programSupplier));

            return;
        }

        if (picking || (effects.isNeutral() && surface.intensity() == 0F)
            || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(programSupplier);

            return;
        }

        Supplier<GlProgram> supplier = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? programSupplier : mode == 2 ? () -> BBSShaders.getSurfaceEmission(surface.intensity() < 0F)
                : nativeProgram ? programSupplier : BBSShaders::getModel;
        GlProgram shader = supplier.get();

        if (shader == null || shader.getProgramId() <= 0)
        {
            geometry.accept(programSupplier);

            return;
        }

        BBSShaders.withProgram(shader, prog ->
        {
            int normalLoc = GL20.glGetUniformLocation(prog.getProgramId(), "NormalMat");

            if (normalLoc >= 0)
            {
                /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
                float[] buffer = new float[9];

                new Matrix3f().get(buffer);
                GL30.glUniformMatrix3fv(normalLoc, false, buffer);
            }
        });

        if (!ColorMaskUniformScope.supports(shader.getProgramId()))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            if (mode != 2) geometry.accept(programSupplier);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(root.last().pose());

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getProgramId(), effects, rootView, surface, mode))
        {
            geometry.accept(supplier);
        }
    }

    private MaskedModelColorPass()
    {}
}
