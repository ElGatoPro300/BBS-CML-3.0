package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.BbsRenderPipelines;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Vanilla sprites and saved contents, sampled entirely at the film cursor. */
public final class PovToastRenderer
{
    public record Card(int width, int height, List<FormattedCharSequence> heading, List<FormattedCharSequence> message)
    {}

    public static Card measure(PovToastClip clip, float tick)
    {
        Minecraft client = Minecraft.getInstance();
        int width = clip.type.get().equals("system") ? 230 : 160;
        List<FormattedCharSequence> heading = client.font.split(PovClientText.resolve(clip.heading.interpolate(tick, PovText.empty())), width - 35);
        List<FormattedCharSequence> message = client.font.split(PovClientText.resolve(clip.message.interpolate(tick, PovText.empty())), width - 35);
        heading = List.copyOf(heading.subList(0, Math.min(32, heading.size())));
        message = List.copyOf(message.subList(0, Math.min(32, message.size())));
        int height = Math.max(32, 14 + (heading.size() + message.size()) * 9 + (clip.progressVisible.interpolate(tick, false) ? 4 : 0));
        return new Card(width, height, heading, message);
    }

    public static void draw(GuiGraphicsExtractor context, PovToastClip clip, float tick)
    {
        draw(context, clip, tick, measure(clip, tick));
    }

    public static void draw(GuiGraphicsExtractor context, PovToastClip clip, float tick, Card card)
    {
        Minecraft client = Minecraft.getInstance();
        String type = switch (clip.type.get())
        {
            case "recipe", "tutorial", "system" -> clip.type.get();
            default -> "advancement";
        };
        float enter = Math.clamp(tick / 12F, 0F, 1F);
        float exit = Math.clamp((clip.sourceOffset.get() + clip.duration.get() - tick) / 12F, 0F, 1F);
        float slide = Math.min(enter * enter, exit * exit);
        context.pose().pushMatrix();
        try
        {
            context.pose().translate(card.width() * (1F - slide), 0F);
            context.blitSprite(BbsRenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("toast/" + type), 0, 0, card.width(), card.height());
            boolean dark = type.equals("recipe") || type.equals("tutorial");
            int color = clip.headingColor.interpolate(tick, Color.rgba(dark ? 0xFF500050 : 0xFFFFFF00)).getARGBColor();
            int y = 7;
            for (FormattedCharSequence line : card.heading())
            {
                context.text(client.font, line, 30, y, color, false);
                y += 9;
            }
            y += 2;
            for (FormattedCharSequence line : card.message())
            {
                context.text(client.font, line, 30, y, dark ? 0xFF000000 : 0xFFFFFFFF, false);
                y += 9;
            }
            ItemStack item = HotbarClientItems.decode(clip.item.interpolate(tick, ""));
            if (!item.isEmpty())
            {
                context.fakeItem(item, 8, 8);
            }
            else if (type.equals("tutorial"))
            {
                TutorialToast.Icons icon;
                try
                {
                    icon = TutorialToast.Icons.valueOf(clip.tutorialIcon.get());
                }
                catch (IllegalArgumentException ignored)
                {
                    icon = TutorialToast.Icons.MOVEMENT_KEYS;
                }
                icon.extractRenderState(context, 6, 6);
            }
            if (clip.progressVisible.interpolate(tick, false))
            {
                context.fill(3, card.height() - 4, card.width() - 3, card.height() - 3, 0xFFFFFFFF);
                context.fill(3, card.height() - 4, 3 + (int) ((card.width() - 6) * Math.clamp(clip.progress.interpolate(tick, 0F), 0F, 1F)), card.height() - 3, 0xFF00AA00);
            }
        }
        finally
        {
            context.pose().popMatrix();
        }
    }

    private PovToastRenderer()
    {}
}
