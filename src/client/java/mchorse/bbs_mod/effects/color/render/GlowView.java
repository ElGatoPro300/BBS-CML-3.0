package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.SurfaceColor;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlProgram;

/** Captures a radius group immediately, preserving animated geometry and model-space masks. */
final class GlowView implements AutoCloseable
{
    final GlowTargets targets = new GlowTargets(true);
    boolean populated;

    void capture(SurfaceColor surface, ColorPassPlan layers, ColorBounds bounds, PoseStack root, ColorShaders shaders, Color color, ModelSurfaceColorPass.Draw draw)
    {
        BBSRendering.renderOffscreen(() ->
        {
            try (RenderPassState state = new RenderPassState())
            {
                int sourceTexture = ShaderDrawScope.getShaderTexture(0);
                int width = state.viewport[2];
                int height = state.viewport[3];
                if (width <= 0 || height <= 0)
                {
                    return;
                }
                if (width != this.targets.width || height != this.targets.height)
                {
                    this.populated = false;
                }
                this.targets.ensure(width, height);
                if (!this.populated)
                {
                    this.targets.clear();
                }
                this.populated = true;
                this.targets.buffer.bind();
                state.prepareMask(width, height);
                ShaderDrawScope.setShaderTexture(0, sourceTexture);
                GlProgram shader = shaders.capture();
                Matrix4f rootView = new Matrix4f(RenderSystem.getModelViewMatrixCopy()).mul(root.last().pose());
                Color radiance = color.copy();
                /* Compress radiance before half-float storage; high intensities remain finite. */
                float strength = (float) Math.log1p(surface.intensity());
                radiance.r *= strength;
                radiance.g *= strength;
                radiance.b *= strength;
                try (ColorMaskUniformScope uniforms = new ColorMaskUniformScope(
                    new ColorEffects(0F, 1F, 0F, 1F, surface.mask()), rootView, surface, 2);
                    ColorLayerUniformScope masks = layers.isEmpty() ? null : new ColorLayerUniformScope(shader, layers, bounds, rootView, ColorWorldView::current))
                {
                    FlatQuadGlow.capturing(() -> draw.render(shaders::capture, radiance, LightTexture.FULL_BRIGHT));
                }
            }
        });
    }

    @Override
    public void close()
    {
        this.targets.close();
    }
}
