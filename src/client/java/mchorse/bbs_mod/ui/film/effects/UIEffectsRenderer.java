package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Map;

public class UIEffectsRenderer
{
    private static final ColorTintPass colorTintPass = new ColorTintPass();
    private static final EyeMaskPass eyeMaskPass = new EyeMaskPass();
    private static final LetterboxPass letterboxPass = new LetterboxPass();

    public static void renderEffects(MatrixStack stack, Batcher2D batcher, ClipContext context)
    {
        if (context == null || batcher == null)
        {
            return;
        }

        Map<String, Double> values = EffectsClip.getValues(context);
        Map<String, Integer> colorValues = EffectsClip.getColorValues(context);

        boolean hasValues = values != null && !values.isEmpty();
        boolean hasColorValues = colorValues != null && !colorValues.isEmpty();

        if (!hasValues && !hasColorValues)
        {
            return;
        }

        /* 1. GPU Post-processing shader pass */
        EffectsShader.apply(values, colorValues);

        /* 2. 2D geometric and color overlay passes */
        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        int width = fb.textureWidth / 2;
        int height = fb.textureHeight / 2;

        if (width <= 0 || height <= 0)
        {
            width = MinecraftClient.getInstance().getWindow().getScaledWidth();
            height = MinecraftClient.getInstance().getWindow().getScaledHeight();
        }

        ProjectionType oldType = RenderSystem.getProjectionType();
        Matrix4f cache = new Matrix4f(RenderSystem.getProjectionMatrix());
        float zExtent = Math.max(1000F, Math.max(width, height) * 8F);
        Matrix4f ortho = new Matrix4f().ortho(0, width, height, 0, -zExtent, zExtent);

        RenderSystem.setProjectionMatrix(ortho, ProjectionType.ORTHOGRAPHIC);
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);

        colorTintPass.render(batcher, width, height, values, colorValues);
        eyeMaskPass.render(batcher, width, height, values, colorValues);
        letterboxPass.render(batcher, width, height, values, colorValues);

        RenderSystem.setProjectionMatrix(cache, oldType);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
    }
}
