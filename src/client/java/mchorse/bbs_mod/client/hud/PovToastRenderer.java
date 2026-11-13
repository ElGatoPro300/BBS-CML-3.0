package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** Vanilla sprites and saved contents, sampled entirely at the film cursor. */
public final class PovToastRenderer
{
    public static void draw(DrawContext context, PovToastClip clip, float tick)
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
            context.getMatrices().translate(clip.layout.nativeWidth * (1F - slide), 0F, 0F);
            context.drawGuiTexture(Identifier.ofVanilla("toast/" + type), 0, 0, 160, 32);
            boolean dark = type.equals("recipe") || type.equals("tutorial");
            int color = clip.headingColor.interpolate(tick, Color.rgba(dark ? 0xFF500050 : 0xFFFFFF00)).getARGBColor();
            context.drawText(client.textRenderer, client.textRenderer.trimToWidth(clip.heading.interpolate(tick, ""), 125), 30, 7, color, false);
            context.drawText(client.textRenderer, client.textRenderer.trimToWidth(clip.message.interpolate(tick, ""), 125), 30, 18, dark ? 0xFF000000 : 0xFFFFFFFF, false);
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
                context.fill(3, 28, 157, 29, 0xFFFFFFFF);
                context.fill(3, 28, 3 + (int) (154F * MathHelper.clamp(clip.progress.interpolate(tick, 0F), 0F, 1F)), 29, 0xFF00AA00);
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
