package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.pov.PovMenuPresets;
import mchorse.bbs_mod.film.replays.pov.PovHudTracks;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuButton;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.util.math.MathHelper;

/** Saved menu painting only: no real screens, button callbacks, respawns or disconnections. */
public final class PovMenuRenderer
{
    public static void draw(DrawContext context, PovMenuClip source, float tick)
    {
        draw(context, source, tick, null, tick);
    }

    public static void draw(DrawContext context, PovMenuClip source, float tick, PovHudTracks style, float styleTick)
    {
        PovMenuClip clip = source;
        if (!clip.recorded.get() && clip.buttons.getList().isEmpty())
        {
            clip = new PovMenuClip();
            PovMenuPresets.apply(clip, source.type.get(), source.canvasWidth.get(), source.canvasHeight.get());
        }
        MinecraftClient client = MinecraftClient.getInstance();
        int width = source.canvasWidth.get();
        int height = source.canvasHeight.get();
        float shade = MathHelper.clamp(clip.shade.interpolate(tick, 1F), 0F, 1F);
        String type = clip.type.get();
        if (type.equals("sleep"))
        {
            context.fill(0, 0, width, height, (int) (220F * shade) << 24 | 0x101020);
        }
        else
        {
            boolean death = type.equals("death");
            context.fillGradient(0, 0, width, height, (int) ((death ? 96F : 160F) * shade) << 24 | (death ? 0x500000 : 0x101010),
                (int) (160F * shade) << 24 | (death ? 0x803030 : 0x101010));
            context.getMatrices().pushMatrix();
            try
            {
                float scale = death ? 2F : 1F;
                context.getMatrices().scale(scale, scale);
                context.drawCenteredTextWithShadow(client.textRenderer, PovClientText.resolve(clip.heading.interpolate(tick, PovText.empty())),
                    (int) (width / (2F * scale)), death ? 30 : 40, 0xFFFFFFFF);
            }
            finally
            {
                context.getMatrices().popMatrix();
            }
            if (death)
            {
                context.drawCenteredTextWithShadow(client.textRenderer, PovClientText.resolve(clip.message.interpolate(tick, PovText.empty())), width / 2, 85, 0xFFFFFFFF);
                context.drawCenteredTextWithShadow(client.textRenderer, PovClientText.resolve(clip.score.interpolate(tick, PovText.empty())), width / 2, 100, 0xFFFFFFFF);
            }
        }
        boolean pointer = source.cursorVisible.interpolate(tick, false);
        int mouseX = pointer ? (int) (source.cursorX.interpolate(tick, 0.5D) * width) : -100;
        int mouseY = pointer ? (int) (source.cursorY.interpolate(tick, 0.5D) * height) : -100;
        for (PovMenuButton data : clip.buttons.getList())
        {
            if (!data.visible.interpolate(tick, true))
            {
                continue;
            }
            ButtonWidget button = ButtonWidget.builder(PovClientText.resolve(data.text.interpolate(tick, PovText.empty())), widget -> {})
                .dimensions((int) Math.round(data.x.interpolate(tick, 0D)), (int) Math.round(data.y.interpolate(tick, 0D)),
                    Math.max(1, (int) Math.round(data.width.interpolate(tick, 200D))), Math.max(1, (int) Math.round(data.height.interpolate(tick, 20D)))).build();
            button.active = data.active.interpolate(tick, true);
            button.render(context, mouseX, mouseY, 0F);
        }
        if (pointer)
        {
            PovPointerRenderer.draw(context, style, styleTick, mouseX, mouseY);
        }
    }

    private PovMenuRenderer()
    {}
}
