package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparencyBrightness;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.effects.color.mask.SpatialColorMask;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/** Model color orchestration, with emission excluded from picking and shadow passes. */
public final class ModelSurfaceColorPass
{
    @FunctionalInterface
    public interface Draw
    {
        void render(Supplier<ShaderProgram> program, Color color, int light);
    }

    /** With the effects of the colour modifiers of the form, placed in {@code bounds} when their masks are relative to the form. */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, Color color, int light, Draw draw)
    {
        render(plan, bounds, picking, root, program, ColorShaders.ENTITY, color, light, draw);
    }

    /**
     * With a different draw for the passes added over the form (the glows and the luminous paints), which can draw more than the
     * first draw does.
     */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, Color color, int light, Draw draw, Draw added)
    {
        render(plan, bounds, picking, root, program, ColorShaders.ENTITY, color, light, draw, added);
    }

    /** With the shaders of a vertex format, for geometry that has not the entity one (the text of a label). */
    public static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, ColorShaders shaders, Color color, int light, Draw draw)
    {
        render(plan, bounds, picking, root, program, shaders, color, light, draw, draw);
    }

    private static void render(ColorPassPlan plan, ColorBounds bounds, boolean picking, MatrixStack root,
        Supplier<ShaderProgram> program, ColorShaders shaders, Color color, int light, Draw draw, Draw added)
    {
        if (picking || BBSRendering.isIrisShadowPass())
        {
            draw.render(program, color, light);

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
    public static void renderAddedPasses(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Supplier<ShaderProgram> program, Color color, Draw draw)
    {
        renderAddedPasses(plan, bounds, root, program, ColorShaders.ENTITY, color, draw);
    }

    /** With the shaders of a vertex format, for geometry that has not the entity one (the outline of the text of a label). */
    public static void renderAddedPasses(ColorPassPlan plan, ColorBounds bounds, MatrixStack root, Supplier<ShaderProgram> program, ColorShaders shaders, Color color, Draw draw)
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

    /* TEMP-DIAG soft-glow */
    private static String diagLast = "";
    private static long diagTime;

    /* TEMP-DIAG soft-glow */
    private static void diag(SurfaceColor glow, Supplier<ShaderProgram> program, ColorShaders shaders, Color color)
    {
        ShaderProgram shader = program.get();
        String state = "alphaOpaque=" + (color.a >= 0.999F) + " shaders=" + shaders + " program=" + (shader == null ? "null" : shader.getName())
            + " pack=" + VanillaFormColorPass.usesPack() + " world=" + BBSRendering.isRenderingWorld() + " offscreen=" + BBSRendering.isRenderingOffscreen()
            + " brightness=" + SoftTransparencyBrightness.applies(color.a)
            + " depthMask=" + GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK) + " depthFunc=" + GL11.glGetInteger(GL11.GL_DEPTH_FUNC)
            + " depthTest=" + GL11.glIsEnabled(GL11.GL_DEPTH_TEST) + " blend=" + GL11.glIsEnabled(GL11.GL_BLEND)
            + " fbo=" + GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
            + " intensity=" + glow.intensity() + " radius=" + glow.radius() + " flatMix=" + glow.flatMix();
        long now = System.currentTimeMillis();

        if (!state.equals(diagLast) || now - diagTime > 2000L)
        {
            diagLast = state;
            diagTime = now;
            LoggerFactory.getLogger("BBS/DiagSoftGlow").info("alpha={} {}", color.a, state);
        }
    }

    /** A glow: the halo of its radius, then the fullbright redraw (or the darkening one when the intensity is negative). */
    private static void glow(SurfaceColor glow, ColorPassPlan layers, ColorBounds bounds, MatrixStack root,
        Supplier<ShaderProgram> program, ColorShaders shaders, Color color, Draw draw)
    {
        if (glow.intensity() == 0F)
        {
            return;
        }

        /* TEMP-DIAG soft-glow: remove with the rest of the TEMP-DIAG lines */
        diag(glow, program, shaders, color);

        ModelGlowRenderer.get().capture(glow, layers, bounds, root, shaders, color, draw);

        Color emission = color.copy();
        /* Half-float HDR targets cannot represent brighter finite colors. */
        float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

        emission.r *= magnitude;
        emission.g *= magnitude;
        emission.b *= magnitude;

        try (RenderPassState state = new RenderPassState())
        {
            RenderSystem.enableBlend();
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.blendFunc(glow.intensity() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO,
                glow.intensity() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
            redrawingIntensity = glow.intensity();

            try
            {
                redraw(() -> MaskedModelColorPass.renderSurface(glow, 2, layers, bounds, root, program, shaders,
                    selected -> draw.render(selected, emission, LightmapTextureManager.MAX_LIGHT_COORDINATE)));
            }
            finally
            {
                redrawingIntensity = 1F;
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

    /**
     * A luminous paint: a redraw of the form in one flat colour, with the opacity of its intensity, over what is lit.
     * The native shader writes premultiplied colour; a shader pack's program does not.
     */
    private static void luminous(ColorPassPlan.Step step, ColorBounds bounds, MatrixStack root,
        Supplier<ShaderProgram> program, ColorShaders shaders, Color color, Draw draw)
    {
        SurfaceColor paint = new SurfaceColor(step.a(), step.b(), step.c(), step.d(), SpatialColorMask.DISABLED);
        Color flat = new Color().set(1F, 1F, 1F, color.a);
        boolean pack = VanillaFormColorPass.usesPack();

        try (RenderPassState state = new RenderPassState())
        {
            RenderSystem.enableBlend();
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.blendFunc(pack ? GL11.GL_SRC_ALPHA : GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            redraw(() -> MaskedModelColorPass.renderSurface(paint, 3, ColorPassPlan.of(step), bounds, root, program, shaders,
                selected -> draw.render(selected, flat, LightmapTextureManager.MAX_LIGHT_COORDINATE)));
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

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();

        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);

        if (pull)
        {
            RenderSystem.polygonOffset(-1F, -1F);
            RenderSystem.enablePolygonOffset();
        }

        try
        {
            draw.run();
        }
        finally
        {
            if (pull)
            {
                RenderSystem.disablePolygonOffset();
            }

            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    private ModelSurfaceColorPass()
    {}
}
