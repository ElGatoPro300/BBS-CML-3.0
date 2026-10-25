package mchorse.bbs_mod.effects.glint.render;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.glint.GlintClock;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.Supplier;

/**
 * The enchantment glint over a model: the same pass vanilla draws over an enchanted item. The geometry of the form is
 * drawn again with the glint program of the game (a shader pack replaces it by its own, which is why the glint of a
 * pack glows or not as an enchanted item does there), the glint texture, the additive blend and the texture matrix of
 * the style, over what the form already drew. The program takes position and texture only, so the mesh is built in that
 * format. Every layer of the table is a pass, in stack order.
 */
public final class GlintModelPass
{
    private GlintModelPass()
    {}

    /** Whether speed and strength are relative to the accessibility options of the player (the setting, on by default). */
    private static boolean followPlayerOptions()
    {
        return BBSSettings.glintFollowPlayerOptions == null || BBSSettings.glintFollowPlayerOptions.get();
    }

    /**
     * Draws the glints that reach the whole form.
     *
     * @param opacity the opacity the form is drawn with, which fades the glint like the armor of a soft form
     * @param draw    draws the geometry with the program it is given (the textures of the form must not be bound by it)
     */
    public static void render(GlintTable table, float opacity, GlintFamily family, ModelSurfaceColorPass.Draw draw)
    {
        if (table == null || BBSRendering.isIrisShadowPass())
        {
            return;
        }

        for (GlintStyle style : table.formStyles())
        {
            GlintStyle faded = style.faded(opacity);

            if (faded.isVisible())
            {
                layer(faded, family, draw);
            }
        }
    }

    private static void layer(GlintStyle style, GlintFamily family, ModelSurfaceColorPass.Draw draw)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        long time = GlintClock.timeMs(style, Util.getMeasuringTimeMs());
        long cycle = GlintClock.cycle(time, GlintClock.speedFactor(followPlayerOptions(), client.options.getGlintSpeed().getValue(), style.speed()));
        Matrix4f matrix = new Matrix4f()
            .translation(-GlintClock.offsetU(cycle), GlintClock.offsetV(cycle), 0F)
            .rotateZ(GlintClock.rotation(style.angle()))
            .scale(family.scale(style.scale()));
        Identifier texture = family == GlintFamily.ITEM ? ItemRenderer.ITEM_ENCHANTMENT_GLINT : ItemRenderer.ENTITY_ENCHANTMENT_GLINT;
        Supplier<ShaderProgram> program = family == GlintFamily.ITEM ? GameRenderer::getRenderTypeGlintProgram : GameRenderer::getRenderTypeArmorEntityGlintProgram;
        float previousAlpha = RenderSystem.getShaderGlintAlpha();
        float[] previousColor = RenderSystem.getShaderColor().clone();
        int tint = style.color();

        try (RenderPassState state = new RenderPassState())
        {
            client.getTextureManager().getTexture(texture).setFilter(true, false);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_COLOR, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            RenderSystem.depthMask(false);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.disableCull();
            RenderSystem.setTextureMatrix(matrix);
            RenderSystem.setShaderGlintAlpha(GlintClock.strength(followPlayerOptions(), client.options.getGlintStrength().getValue(), style.intensity()));
            RenderSystem.setShaderColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, (tint >>> 24) / 255F);

            ModelSurfaceColorPass.redraw(() -> draw.render(program, new Color().set(1F, 1F, 1F, 1F), LightmapTextureManager.MAX_LIGHT_COORDINATE));
        }
        finally
        {
            RenderSystem.resetTextureMatrix();
            RenderSystem.setShaderGlintAlpha(previousAlpha);
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
        }
    }
}
