package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.mixin.client.PovAdvancementToastAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeToastAccessor;
import mchorse.bbs_mod.mixin.client.PovSystemToastAccessor;
import mchorse.bbs_mod.mixin.client.PovToastEntryAccessor;
import mchorse.bbs_mod.mixin.client.PovToastManagerAccessor;
import mchorse.bbs_mod.mixin.client.PovTutorialToastAccessor;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.advancement.AdvancementDisplay;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.AdvancementToast;
import net.minecraft.client.toast.RecipeToast;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Take-owned notification capture; never inserts or replays notifications in the live manager. */
public final class PovToastCapture
{
    private final Clips data;
    private final Map<Toast, PovToastClip> captured = new IdentityHashMap<>();

    private static void write(PovToastClip clip, int tick, Text title, Text message, ItemStack item)
    {
        PovRecording.write(clip.heading, tick, PovClientText.capture(title));
        PovRecording.write(clip.message, tick, PovClientText.capture(message));
        PovRecording.write(clip.item, tick, HotbarClientItems.encode(item));
    }

    public PovToastCapture(Clips data)
    {
        this.data = data;
    }

    public void capture(MinecraftClient client, int tick)
    {
        PovToastManagerAccessor manager = (PovToastManagerAccessor) client.getToastManager();
        List<Toast> current = new ArrayList<>();
        for (Object entry : manager.bbs$getPovToastEntries())
        {
            current.add(((PovToastEntryAccessor) entry).bbs$getPovToast());
        }
        current.addAll(manager.bbs$getPovToastQueue());
        this.captured.keySet().retainAll(current);
        for (Toast toast : current)
        {
            if (!(toast instanceof AdvancementToast || toast instanceof RecipeToast || toast instanceof TutorialToast || toast instanceof SystemToast))
            {
                continue;
            }
            PovToastClip clip = this.captured.get(toast);
            if (clip == null)
            {
                clip = new PovToastClip();
                clip.tick.set(tick);
                clip.recorded.set(true);
                clip.layer.set(this.data.findFreeLayer(clip));
                clip.layout.uniform.y.set(4D + Math.min(4, this.captured.size()) * 32D);
                this.data.addClip(clip);
                this.captured.put(toast, clip);
            }
            int local = tick - clip.tick.get();
            clip.duration.set(Math.max(clip.duration.get(), local + 1));
            clip.layer.set(this.data.findFreeLayer(clip));
            this.sample(client, toast, clip, local);
        }
    }

    private void sample(MinecraftClient client, Toast toast, PovToastClip clip, int tick)
    {
        if (toast instanceof AdvancementToast advancement)
        {
            AdvancementDisplay display = ((PovAdvancementToastAccessor) advancement).bbs$getPovAdvancement().value().display().orElse(null);
            if (display != null)
            {
                clip.type.set("advancement");
                write(clip, tick, display.getFrame().getToastText(), display.getTitle(), display.getIcon());
                PovRecording.write(clip.headingColor, tick, Color.rgba(display.getFrame() == AdvancementFrame.CHALLENGE ? 0xFFFF88FF : 0xFFFFFF00));
            }
        }
        else if (toast instanceof RecipeToast recipe)
        {
            clip.type.set("recipe");
            List<RecipeEntry<?>> recipes = ((PovRecipeToastAccessor) recipe).bbs$getPovRecipes();
            ItemStack icon = recipes.isEmpty() ? ItemStack.EMPTY : recipes.get(Math.floorMod(tick / 20, recipes.size())).value().getResult(client.world.getRegistryManager());
            write(clip, tick, Text.translatable("recipe.toast.title"), Text.translatable("recipe.toast.description"), icon);
        }
        else if (toast instanceof TutorialToast tutorial)
        {
            PovTutorialToastAccessor access = (PovTutorialToastAccessor) tutorial;
            clip.type.set("tutorial");
            clip.tutorialIcon.set(access.bbs$getPovTutorialType().name());
            write(clip, tick, access.bbs$getPovTutorialTitle(), access.bbs$getPovTutorialDescription(), ItemStack.EMPTY);
            PovRecording.write(clip.progressVisible, tick, access.bbs$hasPovTutorialProgress());
            PovRecording.write(clip.progress, tick, access.bbs$getPovTutorialProgress());
        }
        else if (toast instanceof SystemToast system)
        {
            PovSystemToastAccessor access = (PovSystemToastAccessor) system;
            clip.type.set("system");
            Text original = ((PovSystemToastText) system).bbs$povDescription();
            if (original != null)
            {
                write(clip, tick, access.bbs$getPovSystemTitle(), original, ItemStack.EMPTY);
                return;
            }
            MutableText message = Text.empty();
            for (OrderedText line : access.bbs$getPovSystemLines())
            {
                if (!message.getString().isEmpty())
                {
                    message.append("\n");
                }
                line.accept((index, style, codePoint) ->
                {
                    message.append(Text.literal(new String(Character.toChars(codePoint))).setStyle(style));
                    return true;
                });
            }
            write(clip, tick, access.bbs$getPovSystemTitle(), message, ItemStack.EMPTY);
        }
    }
}
