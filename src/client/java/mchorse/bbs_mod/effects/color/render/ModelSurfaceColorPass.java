package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.utils.colors.Color;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

/** Model color orchestration, with emission excluded from picking and shadow passes. */
public final class ModelSurfaceColorPass
{
    @FunctionalInterface
    public interface Draw
    {
        void render(Supplier<GlProgram> program, Color color, int light);
    }

    public static void render(ColorEffects effects, boolean picking, PoseStack root,
        Supplier<GlProgram> program, Color color, int light, Draw draw)
    {
        render(effects, picking, root, program, color, light, draw, false);
    }

    public static void render(ColorEffects effects, boolean picking, PoseStack root,
        Supplier<GlProgram> program, Color color, int light, Draw draw, boolean nativeProgram)
    {
        if (picking || BBSRendering.isIrisShadowPass())
        {
            draw.render(program, color, light);

            return;
        }

        ColorEffects grading = new ColorEffects(effects.brightness(), effects.contrast(), effects.hue(), effects.saturation(),
            effects.mask(), effects.paint(), SurfaceColor.DISABLED);
        MaskedModelColorPass.render(grading, false, root, program, graded -> draw.render(graded, color, light), nativeProgram);

        SurfaceColor glow = effects.glow();

        if (glow.intensity() == 0F)
        {
            return;
        }

        ModelGlowRenderer.get().capture(glow, root, color, draw);

        Color emission = color.copy();
        /* Half-float HDR targets cannot represent brighter finite colors. */
        float magnitude = Math.min(65504F, Math.max(1F, Math.abs(glow.intensity())));

        emission.r *= magnitude;
        emission.g *= magnitude;
        emission.b *= magnitude;

        try (RenderPassState state = new RenderPassState())
        {
            GlStateManager._enableBlend(0);
            GlStateManager._depthMask(false);
            GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            GL11.glBlendFunc(glow.intensity() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO,
                glow.intensity() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
            MaskedModelColorPass.renderSurface(glow, 2, root, program,
                selected -> draw.render(selected, emission, LightTexture.FULL_BRIGHT));
        }
    }

    private ModelSurfaceColorPass()
    {}
}
