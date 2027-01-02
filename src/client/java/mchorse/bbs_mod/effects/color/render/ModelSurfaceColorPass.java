package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftFade;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.platform.ShaderFog;
import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.PoseStack;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

/** Model color orchestration, with emission excluded from picking and shadow passes. */
public final class ModelSurfaceColorPass
{
    @FunctionalInterface
    public interface Draw
    {
        void render(Supplier<GpuProgram> program, Color color, int light);
    }

    /** With the effects of the colour modifiers of the form, placed in {@code bounds} when their masks are relative to the form. */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, PoseStack root,
        Supplier<GpuProgram> program, Color color, int light, Draw draw)
    {
        render(plan, bounds, picking, root, program, ColorShaders.ENTITY, color, light, draw);
    }

    /**
     * With a different draw for the passes added over the form (the glows and the luminous paints), which can draw more than the
     * first draw does.
     */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, PoseStack root,
        Supplier<GpuProgram> program, Color color, int light, Draw draw, Draw added)
    {
        render(plan, bounds, picking, root, program, ColorShaders.ENTITY, color, light, draw, added);
    }

    /** With the shaders of a vertex format, for geometry that has not the entity one (the text of a label). */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, PoseStack root,
        Supplier<GpuProgram> program, ColorShaders shaders, Color color, int light, Draw draw)
    {
        render(plan, bounds, picking, root, program, shaders, color, light, draw, draw);
    }

    private static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, PoseStack root,
        Supplier<GpuProgram> program, ColorShaders shaders, Color color, int light, Draw draw, Draw added)
    {
        if (picking || BBSRendering.isIrisShadowPass())
        {
            if (!picking && plan.isHaloOnly())
            {
                return;
            }

            draw.render(program, color, light);

            return;
        }

        if (plan.isHaloOnly())
        {
            renderAddedPasses(plan.glowOnly(), bounds, root, program, shaders, color, added);

            return;
        }

        if (shaders == ColorShaders.TEXT)
        {
            MaskedModelColorPass.renderText(plan.shaderSteps(), bounds, root, graded -> draw.render(graded, color, light));
        }
        else
        {
            MaskedModelColorPass.render(plan.shaderSteps(), bounds, root, program, graded -> draw.render(graded, color, light));
        }

        renderAddedPasses(plan, bounds, root, program, shaders, color, added);
    }

    /** Only the passes drawn over the form (the glows and the luminous paints), with no draw of the form itself. */
    public static void renderAddedPasses(ColorPassPlan plan, ColorBounds bounds, PoseStack root, Supplier<GpuProgram> program, Color color, Draw draw)
    {
        renderAddedPasses(plan, bounds, root, program, ColorShaders.ENTITY, color, draw);
    }

    /** With the shaders of a vertex format, for geometry that has not the entity one (the outline of the text of a label). */
    public static void renderAddedPasses(ColorPassPlan plan, ColorBounds bounds, PoseStack root, Supplier<GpuProgram> program, ColorShaders shaders, Color color, Draw draw)
    {
        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.GLOW))
        {
            glow(new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED, step.e(), step.flatMix()), ColorPassPlan.of(step), bounds, root, program, shaders, color, draw);
        }

        for (ColorPassPlan.Step step : plan.passes(ColorPassPlan.Kind.LUMINOUS))
        {
            luminous(step, bounds, root, program, shaders, color, draw);
        }
    }

    /** A glow: the halo of its radius, then the fullbright redraw (or the darkening one when the intensity is negative). */
    private static void glow(SurfaceColor glow, ColorPassPlan layers, ColorBounds bounds, PoseStack root,
        Supplier<GpuProgram> program, ColorShaders shaders, Color color, Draw draw)
    {
        if (glow.intensity() == 0F)
        {
            return;
        }

        ModelGlowRenderer.get().capture(glow, layers, bounds, root, shaders, color, draw);

        if (layers.isHaloOnly())
        {
            return;
        }

        Color emission = color.copy();
        /* Half-float HDR targets cannot represent brighter finite colors. */
        float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

        emission.r *= magnitude;
        emission.g *= magnitude;
        emission.b *= magnitude;

        try (RenderPassState state = new RenderPassState())
        {
            GlState.enableBlend();
            GlState.depthMask(false);
            DepthConvention.depthCloserOrEqual();
            GlState.blendFunc(glow.intensity() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO,
                glow.intensity() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
            redrawingIntensity = glow.intensity();
            redrawingBlend = glow.intensity() > 0F ? SurfaceBlend.ADD : SurfaceBlend.DARKEN;
            redrawingMasked = layers.steps().stream().anyMatch((step) -> !step.masks().isEmpty());

            SoftFade fade = BBSModClient.getSoftTransparency().getFade();
            float previous = fade.open(glow.intensity());

            try
            {
                redraw(() -> MaskedModelColorPass.renderSurface(glow, 2, layers, bounds, root, program, shaders,
                    selected -> draw.render(selected, emission, LightTexture.FULL_BRIGHT)));
            }
            finally
            {
                fade.close(previous);
                redrawingIntensity = 1F;
                redrawingBlend = null;
                redrawingMasked = false;
            }
        }
    }

    /**
     * @return the intensity of the glow that is being redrawn (1 outside one): the color it is given is brighter than the color of the form only past 1, so
     *         a draw that takes its brightness from somewhere else (the emission of a pack) needs this to fade in below 1
     */
    public static float redrawingIntensity()
    {
        return redrawingIntensity;
    }

    private static float redrawingIntensity = 1F;

    /** @return how the redraw in progress goes over the form, for the layers whose blend is in their pipeline, or {@code null} outside one */
    public static SurfaceBlend redrawingBlend()
    {
        return redrawingBlend;
    }

    private static SurfaceBlend redrawingBlend;

    /** Runs a draw whose layers go over what there is in some way, whatever they put when they start. */
    static void blending(SurfaceBlend blend, Runnable draw)
    {
        SurfaceBlend previous = redrawingBlend;

        redrawingBlend = blend;

        try
        {
            draw.run();
        }
        finally
        {
            redrawingBlend = previous;
        }
    }

    /** A layer puts its own blend when it starts, and the redraw goes over the form with another one. */
    public static void blendLayer()
    {
        if (redrawingBlend == null)
        {
            return;
        }

        if (redrawingBlend == SurfaceBlend.HALO_DEPTH)
        {
            GlState.colorMask(false, false, false, false);
            GlState.writeDepth(true);

            return;
        }

        GlState.enableBlend();
        GlState.depthMask(false);

        switch (redrawingBlend)
        {
            case HALO ->
            {
                GlState.blendFunc(GL11.GL_ONE, GL11.GL_ONE);
                GlState.depthFunc(GL11.GL_ALWAYS);
            }
            case ADD -> GlState.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            case DARKEN -> GlState.blendFunc(GL11.GL_ZERO, GL11.GL_ONE_MINUS_SRC_ALPHA);
            case COVER -> GlState.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
    }

    /** @return whether the glow that is being redrawn is limited by a mask, which only a program that carries the masks can honour (the emission of a pack cannot) */
    public static boolean redrawingMasked()
    {
        return redrawingMasked;
    }

    private static boolean redrawingMasked;

    /**
     * A luminous paint: a redraw of the form in one flat colour, with the opacity of its intensity, over what is lit.
     */
    private static void luminous(ColorPassPlan.Step step, ColorBounds bounds, PoseStack root,
        Supplier<GpuProgram> program, ColorShaders shaders, Color color, Draw draw)
    {
        Color flat = new Color().set(1F, 1F, 1F, color.a);
        boolean pack = VanillaFormColorPass.usesPack();
        /* In the pass of a pack the program of the pack lights the flat color again: its emission boost adds light instead of shading, which keeps the faces nearly even (they keep a little of
         * their diffuse light). A boost larger than 1 does not help: measured in game, the pack does not add the square of a large one */
        GpuProgram emitting = pack ? program.get() : null;
        boolean boosted = emitting != null && PackEmission.supports(emitting);
        SurfaceColor paint = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED);

        try (RenderPassState state = new RenderPassState())
        {
            GlState.enableBlend();
            GlState.depthMask(false);
            DepthConvention.depthCloserOrEqual();
            /* The program writes the flat color with the opacity of the intensity as its alpha (it does not premultiply it): blended as ONE it added the whole color whatever the intensity, and a
             * paint of 0.01 turned the form white */
            GlState.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            SoftFade fade = BBSModClient.getSoftTransparency().getFade();
            float previous = fade.open(paint.intensity());

            redrawingBlend = SurfaceBlend.COVER;

            try (PackEmission boost = boosted ? new PackEmission(emitting, 1F) : null)
            {
                redraw(() -> MaskedModelColorPass.renderSurface(paint, 3, ColorPassPlan.of(step), bounds, root, program, shaders,
                    selected -> draw.render(selected, flat, LightTexture.FULL_BRIGHT)));
            }
            finally
            {
                fade.close(previous);
                redrawingBlend = null;
            }
        }
    }

    /**
     * A redraw over the form that was just drawn. In the world it is drawn as is. Anywhere else (the inventory, the hotbar,
     * the editor previews) the fog the emission shaders fade by is not the one of a world, so it is turned off, and the
     * redraw is pulled toward the camera, since another program does not give the exact depth of the first draw.
     */
    public static void redraw(Runnable draw)
    {
        redraw(draw, true);
    }

    /**
     * @param pull whether, outside a world, the redraw is pulled toward the camera (for a program whose depth does not
     *             match the first draw); a pass that tests depth equal needs it off
     */
    public static void redraw(Runnable draw, boolean pull)
    {
        redrawing += 1;

        try
        {
            redrawInner(draw, pull);
        }
        finally
        {
            redrawing -= 1;
        }
    }

    /** Whether a redraw of a form is running: a glow or a luminous paint, which set the blend they need (a flat form must not put the default one back). */
    public static boolean isRedrawing()
    {
        return redrawing > 0;
    }

    private static int redrawing;

    private static void redrawInner(Runnable draw, boolean pull)
    {
        if (BBSRendering.isRenderingWorld())
        {
            draw.run();

            return;
        }

        ShaderFog fog = ShaderFog.capture();

        ShaderFog.remove();

        if (pull)
        {
            DepthConvention.polygonOffset(-1F, -1F);
            GlState.enablePolygonOffset();
        }

        try
        {
            draw.run();
        }
        finally
        {
            if (pull)
            {
                GlState.disablePolygonOffset();
            }

            fog.apply();
        }
    }

    private ModelSurfaceColorPass()
    {}
}
