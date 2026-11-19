package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.item.ItemStack;
import net.minecraft.text.OrderedText;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.List;

/** Vanilla sprites and saved contents, sampled entirely at the film cursor. */
public final class PovToastRenderer
{
    public record Card(int width, int height, List<OrderedText> heading, List<OrderedText> message)
    {}

    public static Card measure(PovToastClip clip, float tick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        int width = clip.type.get().equals("system") ? 230 : 160;
        List<OrderedText> heading = client.textRenderer.wrapLines(PovClientText.resolve(clip.heading.interpolate(tick, PovText.empty())), width - 35);
        List<OrderedText> message = client.textRenderer.wrapLines(PovClientText.resolve(clip.message.interpolate(tick, PovText.empty())), width - 35);
        heading = List.copyOf(heading.subList(0, Math.min(32, heading.size())));
        message = List.copyOf(message.subList(0, Math.min(32, message.size())));
        int height = Math.max(32, 14 + (heading.size() + message.size()) * 9 + (clip.progressVisible.interpolate(tick, false) ? 4 : 0));
        return new Card(width, height, heading, message);
    }

    public static void draw(DrawContext context, PovToastClip clip, float tick)
    {
        draw(context, clip, tick, measure(clip, tick));
    }

    public static void draw(DrawContext context, PovToastClip clip, float tick, Card card)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        String type = switch (clip.type.get())
        {
            case "recipe", "tutorial", "system" -> clip.type.get();
            default -> "advancement";
        };
        float enter = MathHelper.clamp(tick / 12F, 0F, 1F);
        float exit = MathHelper.clamp((clip.sourceOffset.get() + clip.duration.get() - tick) / 12F, 0F, 1F);
        float slide = Math.min(enter * enter, exit * exit);
        context.getMatrices().push();
        try
        {
            context.getMatrices().translate(card.width() * (1F - slide), 0F, 0F);
            int v = "advancement".equals(type) ? 0 : "recipe".equals(type) ? 32 : "system".equals(type) ? 64 : 96;
        context.drawTexture(new Identifier("textures/gui/toasts.png"), 0, 0, 0, v, card.width(), card.height());
            boolean dark = type.equals("recipe") || type.equals("tutorial");
            int color = clip.headingColor.interpolate(tick, Color.rgba(dark ? 0xFF500050 : 0xFFFFFF00)).getARGBColor();
            int y = 7;
            for (OrderedText line : card.heading())
            {
                context.drawText(client.textRenderer, line, 30, y, color, false);
                y += 9;
            }
            y += 2;
            for (OrderedText line : card.message())
            {
                context.drawText(client.textRenderer, line, 30, y, dark ? 0xFF000000 : 0xFFFFFFFF, false);
                y += 9;
            }
            ItemStack item = HotbarClientItems.decode(clip.item.interpolate(tick, ""));
            if (!item.isEmpty())
            {
                context.drawItemWithoutEntity(item, 8, 8);
            }
            else if (type.equals("tutorial"))
            {
                TutorialToast.Type icon;
                try
                {
                    icon = TutorialToast.Type.valueOf(clip.tutorialIcon.get());
                }
                catch (IllegalArgumentException ignored)
                {
                    icon = TutorialToast.Type.MOVEMENT_KEYS;
                }
                icon.drawIcon(context, 6, 6);
            }
            if (clip.progressVisible.interpolate(tick, false))
            {
                context.fill(3, card.height() - 4, card.width() - 3, card.height() - 3, 0xFFFFFFFF);
                context.fill(3, card.height() - 4, 3 + (int) ((card.width() - 6) * MathHelper.clamp(clip.progress.interpolate(tick, 0F), 0F, 1F)), card.height() - 3, 0xFF00AA00);
            }
        }
        finally
        {
            context.getMatrices().pop();
        }
    }

    private PovToastRenderer()
    {}
}
