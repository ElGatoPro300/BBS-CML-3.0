package mchorse.bbs_mod.client.hud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;

/** Draws a cropped GUI atlas sprite with explicit vertex tint in 1.21.4. */
public final class HudSpriteRenderer
{
    private HudSpriteRenderer()
    {}

    public static void cropped(DrawContext context, Identifier id, int x, int y, int width, int height, int fullWidth, int color)
    {
        if (width <= 0 || height <= 0 || fullWidth <= 0)
        {
            return;
        }
        Sprite sprite = MinecraftClient.getInstance().getGuiAtlasManager().getSprite(id);
        float u1 = sprite.getMinU();
        float u2 = u1 + (sprite.getMaxU() - u1) * Math.min(width, fullWidth) / fullWidth;
        float v1 = sprite.getMinV();
        float v2 = sprite.getMaxV();
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        context.draw(consumers ->
        {
            VertexConsumer vertices = consumers.getBuffer(RenderLayer.getGuiTextured(sprite.getAtlasId()));
            vertices.vertex(matrix, x, y, 0F).texture(u1, v1).color(color);
            vertices.vertex(matrix, x, y + height, 0F).texture(u1, v2).color(color);
            vertices.vertex(matrix, x + width, y + height, 0F).texture(u2, v2).color(color);
            vertices.vertex(matrix, x + width, y, 0F).texture(u2, v1).color(color);
        });
    }
}
