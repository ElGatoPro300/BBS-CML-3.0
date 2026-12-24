package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTexturePasses;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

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
        Supplier<RenderPipeline> program, Consumer<Supplier<RenderPipeline>> geometry)
    {
        render(ColorEffects.DEFAULT, SurfaceColor.DISABLED, 0, plan, bounds, root, program, ColorShaders.ENTITY, geometry);
    }

    /**
     * The effects the shader runs before lighting, for the text layers of vanilla: their vertices have no normal or
     * overlay, so they are drawn with the text variant of the model shader.
     */
    public static void renderText(ColorPassPlan plan, ColorBounds bounds, PoseStack root, Consumer<Supplier<RenderPipeline>> geometry)
    {
        render(ColorEffects.DEFAULT, SurfaceColor.DISABLED, 0, plan, bounds, root, VanillaFormColorPass.PLAIN, ColorShaders.TEXT, geometry);
    }

    /**
     * A redraw of the form for a colour modifier (mode 2 a glow, mode 3 a luminous paint); {@code layers} holds that
     * effect alone, with the masks that restrict it.
     */
    public static void renderSurface(SurfaceColor surface, int mode, ColorPassPlan layers, ColorBounds bounds, PoseStack root,
        Supplier<RenderPipeline> program, ColorShaders shaders, Consumer<Supplier<RenderPipeline>> geometry)
    {
        render(new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), surface, mode, layers, bounds, root, program, shaders, geometry);
    }

    /** @return whether a program can take a redraw of mode 2 or 3 (a glow or a luminous paint): the native ones and the packs that are patched for it */
    public static boolean supportsRedraw(RenderPipeline shader)
    {
        return shader != null && ColorMaskUniformScope.supports(shader);
    }

    private static void render(ColorEffects effects, SurfaceColor surface, int mode, ColorPassPlan plan, ColorBounds bounds,
        PoseStack root, Supplier<RenderPipeline> program, ColorShaders shaders, Consumer<Supplier<RenderPipeline>> geometry)
    {
        boolean redraw = mode == 2 || mode == 3;

        if ((!redraw && plan.isEmpty()) || BBSRendering.isIrisShadowPass())
        {
            geometry.accept(program);

            return;
        }

        RenderPipeline packText = shaders == ColorShaders.TEXT && VanillaFormColorPass.usesPack() ? IrisTextProgram.get() : null;
        boolean pack = VanillaFormColorPass.usesPack() && (shaders == ColorShaders.ENTITY
            || packText != null && (!redraw || ModelSurfaceColorPass.redrawingMasked() && supportsRedraw(packText)));
        boolean darkening = mode == 2 && surface.intensity() < 0F;
        Supplier<RenderPipeline> resolvedSupplier = pack
            ? (shaders == ColorShaders.TEXT ? IrisTextProgram::get : program)
            : redraw ? () -> shaders.emission(darkening) : shaders::base;
        RenderPipeline shader = resolvedSupplier.get();

        /* CPU geometry already transforms normals; VAO draws replace this with their own matrix. */
        BBSUniforms.MODEL.set("NormalMat", new Matrix3f());

        if (!ColorMaskUniformScope.supports(shader)
            || (!plan.isEmpty() && !ColorLayerUniformScope.supports(shader)))
        {
            /* A shader that cannot take the layers still gets the effects that need no mask, as a grade of the texture */
            if (!redraw)
            {
                renderTexturePasses(ColorTexturePasses.of(plan), () -> geometry.accept(program));
            }

            return;
        }

        Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(root.last().pose());

        try (ColorMaskUniformScope scope = new ColorMaskUniformScope(effects, rootView, surface, mode);
            ColorLayerUniformScope layers = plan.isEmpty() ? null : new ColorLayerUniformScope(plan, bounds, rootView, ColorWorldView::current))
        {
            geometry.accept(resolvedSupplier);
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
