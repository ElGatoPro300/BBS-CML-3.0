package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.camera.clips.hud.BossBarClip;
import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

/** Vanilla sprites and centered text, composed through the shared HUD surface. */
public final class BossBarRenderer
{
    private BossBarRenderer()
    {}

    public static void renderFrame(MatrixStack stack, Batcher2D batcher, BossBarClip.Frame frame)
    {
        HudSurfaceRenderer.render(stack, batcher, Link.bbs("boss_bar_surface"), frame.clip().layout,
            context -> draw(context, frame.state()));
    }

    private static void draw(DrawContext context, BossBarContent.State state)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int textWidth = client.textRenderer.getWidth(state.text());
        float scale = textWidth == 0 ? state.textSize() : Math.min(state.textSize(), BossBarClip.WIDTH / (float) textWidth);
        int barY = state.text().isEmpty() ? 0 : (int) Math.ceil(client.textRenderer.fontHeight * scale) + 2;
        String palette = switch (state.palette())
        {
            case 1 -> "blue";
            case 2 -> "red";
            case 3 -> "green";
            case 4 -> "yellow";
            case 5 -> "purple";
            case 6 -> "white";
            default -> "pink";
        };
        int filled = Math.max(0, Math.min(BossBarClip.WIDTH, (int) (state.progress() * BossBarClip.WIDTH)));
        int tint = state.tint();
        sprite(context, palette + "_background", barY, BossBarClip.WIDTH, tint);
        String notched = "";
        if (state.style() > 0)
        {
            int segments = switch (state.style())
            {
                case 1 -> 6;
                case 2 -> 10;
                case 3 -> 12;
                default -> 20;
            };
            notched = "notched_" + segments;
            sprite(context, notched + "_background", barY, BossBarClip.WIDTH, tint);
        }
        sprite(context, palette + "_progress", barY, filled, tint);
        if (!notched.isEmpty())
        {
            sprite(context, notched + "_progress", barY, filled, tint);
        }
        context.draw();
        if (!state.text().isEmpty() && (state.textColor() >>> 24) != 0)
        {
            MatrixStack matrices = context.getMatrices();
            matrices.push();
            try
            {
                matrices.translate((BossBarClip.WIDTH - textWidth * scale) / 2F, 0F, 0F);
                matrices.scale(scale, scale, 1F);
                context.drawText(client.textRenderer, state.text(), 0, 0, state.textColor(), state.shadow());
                context.draw();
            }
            finally
            {
                matrices.pop();
            }
        }
    }

    private static void sprite(DrawContext context, String name, int y, int width, int tint)
    {
        if (width > 0)
        {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SrcFactor.ONE, GlStateManager.DstFactor.ONE_MINUS_SRC_ALPHA);
            HudSpriteRenderer.cropped(context, Identifier.ofVanilla("boss_bar/" + name), 0, y, width, 5, BossBarClip.WIDTH, tint);
        }
    }
}
