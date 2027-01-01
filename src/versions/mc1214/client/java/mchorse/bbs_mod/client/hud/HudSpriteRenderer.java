package mchorse.bbs_mod.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Draws a cropped GUI atlas sprite with explicit vertex tint in 1.21.4. */
public final class HudSpriteRenderer
{
    private HudSpriteRenderer()
    {}

    public static void cropped(GuiGraphicsExtractor context, Identifier id, int x, int y, int width, int height, int fullWidth, int color)
    {
        if (width <= 0 || height <= 0 || fullWidth <= 0)
        {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getGuiSprites().getSprite(id);
        float u1 = sprite.getU0();
        float u2 = u1 + (sprite.getU1() - u1) * Math.min(width, fullWidth) / fullWidth;
        float v1 = sprite.getV0();
        float v2 = sprite.getV1();
        Matrix4f matrix = context.pose().last().pose();
        context.drawSpecial(consumers ->
        {
            VertexConsumer vertices = consumers.getBuffer(RenderType.guiTextured(sprite.atlasLocation()));
            vertices.addVertex(matrix, x, y, 0F).setUv(u1, v1).setColor(color);
            vertices.addVertex(matrix, x, y + height, 0F).setUv(u1, v2).setColor(color);
            vertices.addVertex(matrix, x + width, y + height, 0F).setUv(u2, v2).setColor(color);
            vertices.addVertex(matrix, x + width, y, 0F).setUv(u2, v1).setColor(color);
        });
    }
}
