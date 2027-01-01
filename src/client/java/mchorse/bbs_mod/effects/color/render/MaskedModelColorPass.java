package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTexturePasses;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL20;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Chooses global texture grading or scoped geometry-aware grading, before model lighting. */
public final class MaskedModelColorPass
{
    /**
     * The effects of the colour modifiers that the shader runs before lighting, placed in {@code bounds} when their masks
     * are relative to the form. Picking never gets here.
     */
    public static void render(ColorPassPlan plan, ColorBounds bounds, PoseStack root,
        Supplier<CompiledShaderProgram> program, Consumer<Supplier<CompiledShaderProgram>> geometry)
    {
        render(ColorEffects.DEFAULT, SurfaceColor.DISABLED, 0, plan, bounds, root, program, ColorShaders.ENTITY, geometry);
    }

    /**
     * The effects the shader runs before lighting, for the text layers of vanilla: their vertices have no normal or
     * overlay, so they are drawn with the text variant of the model shader.
     */
    public static void renderText(ColorPassPlan plan, ColorBounds bounds, PoseStack root, Consumer<Supplier<CompiledShaderProgram>> geometry)
    {
        render(ColorEffects.DEFAULT, SurfaceColor.DISABLED, 0, plan, bounds, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, geometry);
    }

    /**
     * A redraw of the form for a colour modifier (mode 2 a glow, mode 3 a luminous paint); {@code layers} holds that
     * effect alone, with the masks that restrict it.
     */
    public static void renderSurface(SurfaceColor surface, int mode, ColorPassPlan layers, ColorBounds bounds, PoseStack root,
        Supplier<CompiledShaderProgram> program, ColorShaders shaders, Consumer<Supplier<CompiledShaderProgram>> geometry)
    {
        render(new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, layers, bounds, root, program, shaders, geometry);
    }

    /** @return whether a program can take a redraw of mode 2 or 3 (a glow or a luminous paint): the native ones and the packs that are patched for it */
    public static boolean supportsRedraw(CompiledShaderProgram shader)
    {
        return ColorMaskUniformScope.supports(shader.getProgramId()) && GL20.glGetUniformLocation(shader.getProgramId(), "bbsSurfaceMode") >= 0;
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, ColorPassPlan plan, ColorBounds bounds,
        PoseStack root, Supplier<CompiledShaderProgram> program, ColorShaders shaders, Consumer<Supplier<CompiledShaderProgram>> geometry)
    {
        boolean redraw = mode == 2 || mode == 3;

        if ((!redraw && plan.isEmpty()) || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(program);

            return;
        }

        CompiledShaderProgram packText = shaders == ColorShaders.TEXT && VanillaFormColorPass.usesPack() ? IrisTextProgram.get() : null;
        boolean pack = VanillaFormColorPass.usesPack() && (shaders == ColorShaders.ENTITY
            || packText != null && (!redraw || ModelSurfaceColorPass.redrawingMasked() && supportsRedraw(packText)));
        CompiledShaderProgram shader = pack ? (shaders == ColorShaders.TEXT ? IrisTextProgram.get() : program.get()) : redraw ? shaders.emission(mode == 2 && surface.intensity() < 0F) : shaders.base();

        if (shader == BBSShaders.getModel())
        {
            /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
            shader.getUniform("NormalMat").set(new Matrix3f());
        }

        if (!ColorMaskUniformScope.supports(shader.getProgramId())
            || (!plan.isEmpty() && !ColorLayerUniformScope.supports(shader.getProgramId()))
            || (mode != 0 && GL20.glGetUniformLocation(shader.getProgramId(), "bbsSurfaceMode") < 0))
        {
            /* A shader that cannot take the layers still gets the effects that need no mask, as a grade of the texture */
            if (!redraw)
            {
                renderTexturePasses(ColorTexturePasses.of(plan), () -> geometry.accept(program));
            }

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(root.last().pose());
        CompiledShaderProgram previousShader = RenderSystem.getShader();

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(shader.getProgramId(), effects, rootView, surface, mode);
            ColorLayerUniformScope layers = plan.isEmpty() ? null : new ColorLayerUniformScope(shader.getProgramId(), plan, bounds, rootView, ColorWorldView::current))
        {
            geometry.accept(() -> shader);
        }
        finally
        {
            RenderSystem.setShader(previousShader);
        }
    }

    /** The effects that need no mask, on the whole texture: each pass takes the texture the one before it left, and the last one draws. */
    private static void renderTexturePasses(List<ColorEffects> passes, Runnable geometry)
    {
        Runnable draw = geometry;

        for (int i = passes.size() - 1; i >= 0; i--)
        {
            ColorEffects pass = passes.get(i);
            Runnable next = draw;

            draw = () -> ModelColorEffectsPass.render(pass, false, next);
        }

        draw.run();
    }

    private MaskedModelColorPass()
    {}
}
