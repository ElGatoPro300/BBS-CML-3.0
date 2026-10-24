package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL20;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    public static void render(ColorEffects effects, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        render(effects, ColorPassPlan.EMPTY, null, picking, root, program, geometry);
    }

    /** With the effects of the colour modifiers of the form, placed in {@code bounds} when their masks are relative to the form. */
    public static void render(ColorEffects effects, ColorPassPlan plan, ColorBounds bounds, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        render(effects, SurfaceColor.DISABLED, 0, plan, bounds, picking, root, program, geometry);
    }

    public static void renderSurface(SurfaceColor surface, int mode, MatrixStack root,
        Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        renderSurface(surface, mode, ColorPassPlan.EMPTY, null, root, program, geometry);
    }

    /**
     * A redraw of the form for a colour modifier (mode 2 a glow, mode 3 a luminous paint); {@code layers} holds that
     * effect alone, with the masks that restrict it.
     */
    public static void renderSurface(SurfaceColor surface, int mode, ColorPassPlan layers, ColorBounds bounds, MatrixStack root,
        Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        render(new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, layers, bounds, false, root, program, geometry);
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, ColorPassPlan plan, ColorBounds bounds,
        boolean picking, MatrixStack root, Supplier<ShaderProgram> program, Consumer<Supplier<ShaderProgram>> geometry)
    {
        boolean redraw = mode == 2 || mode == 3;

        if (!effects.mask().enabled() && !effects.paint().mask().enabled() && !redraw && plan.isEmpty())
        {
            if (mode == 0) ModelColorEffectsPass.render(effects, picking, () -> geometry.accept(program));
            else ModelColorEffectsPass.renderSurface(surface, mode, () -> geometry.accept(program));

            return;
        }

        if (picking || (effects.isNeutral() && surface.intensity() == 0F && plan.isEmpty())
            || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(program);

            return;
        }

        ShaderProgram shader = BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld()
            ? program.get() : redraw ? BBSShaders.getSurfaceEmission(mode == 2 && surface.intensity() < 0F) : BBSShaders.getModel();

        if (shader == BBSShaders.getModel())
        {
            /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
            shader.getUniform("NormalMat").set(new Matrix3f());
        }

        if (!ColorMaskUniformScope.supports(shader.getGlRef())
            || (!plan.isEmpty() && !ColorLayerUniformScope.supports(shader.getGlRef()))
            || (mode != 0 && GL20.glGetUniformLocation(shader.getGlRef(), "bbsSurfaceMode") < 0))
        {
            /* An unsupported mask must never turn into a global adjustment. */
            if (!redraw) geometry.accept(program);

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.peek().getPositionMatrix());
        ShaderProgram previousShader = RenderSystem.getShader();

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getGlRef(), effects, rootView, surface, mode);
            ColorLayerUniformScope layers = plan.isEmpty() ? null : new ColorLayerUniformScope(shader.getGlRef(), plan, bounds, rootView))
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
