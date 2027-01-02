package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.mixin.client.PovSystemToastAccessor;
import mchorse.bbs_mod.mixin.client.PovToastEntryAccessor;
import mchorse.bbs_mod.mixin.client.PovToastManagerAccessor;
import mchorse.bbs_mod.mixin.client.PovTutorialToastAccessor;
import mchorse.bbs_mod.platform.ShownItems;
import mchorse.bbs_mod.platform.Toasts;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Take-owned notification capture; never inserts or replays notifications in the live manager. */
public final class PovToastCapture
{
    private final Clips data;
    private final Map<Toast, PovToastClip> captured = new IdentityHashMap<>();

    private static void write(PovToastClip clip, int tick, Component title, Component message, ItemStack item)
    {
        PovRecording.write(clip.heading, tick, PovClientText.capture(title));
        PovRecording.write(clip.message, tick, PovClientText.capture(message));
        PovRecording.write(clip.item, tick, HotbarClientItems.encode(item));
    }

    public PovToastCapture(Clips data)
    {
        this.data = data;
    }

    public void capture(Minecraft client, int tick)
    {
        PovToastManagerAccessor manager = Toasts.manager(client);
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

    private void sample(Minecraft client, Toast toast, PovToastClip clip, int tick)
    {
        if (toast instanceof AdvancementToast advancement)
        {
            DisplayInfo display = Toasts.display(advancement);
            if (display != null)
            {
                clip.type.set("advancement");
                write(clip, tick, Toasts.heading(display), display.getTitle(), ShownItems.of(display));
                PovRecording.write(clip.headingColor, tick, Color.rgba(Toasts.isChallenge(display) ? 0xFFFF88FF : 0xFFFFFF00));
            }
        }
        else if (toast instanceof RecipeToast recipe)
        {
            clip.type.set("recipe");
            write(clip, tick, Component.translatable("recipe.toast.title"), Component.translatable("recipe.toast.description"), Toasts.recipe(recipe, tick, client.level.registryAccess()));
        }
        else if (toast instanceof TutorialToast tutorial)
        {
            PovTutorialToastAccessor access = (PovTutorialToastAccessor) tutorial;
            clip.type.set("tutorial");
            clip.tutorialIcon.set(access.bbs$getPovTutorialType().name());
            write(clip, tick, Toasts.title(tutorial), Toasts.description(tutorial), ItemStack.EMPTY);
            PovRecording.write(clip.progressVisible, tick, access.bbs$hasPovTutorialProgress());
            PovRecording.write(clip.progress, tick, access.bbs$getPovTutorialProgress());
        }
        else if (toast instanceof SystemToast system)
        {
            PovSystemToastAccessor access = (PovSystemToastAccessor) system;
            PovSystemToastText text = (PovSystemToastText) system;

            clip.type.set("system");

            Component title = text.bbs$povTitle();

            if (title == null)
            {
                title = joinLines(access.bbs$getPovSystemTitleLines());
            }

            Component original = text.bbs$povDescription();

            if (original != null)
            {
                write(clip, tick, title, original, ItemStack.EMPTY);

                return;
            }

            write(clip, tick, title, joinLines(access.bbs$getPovSystemLines()), ItemStack.EMPTY);
        }
    }

    private static Component joinLines(List<FormattedCharSequence> lines)
    {
        MutableComponent message = Component.empty();

        if (lines != null)
        {
            for (FormattedCharSequence line : lines)
            {
                if (!message.getString().isEmpty())
                {
                    message.append("\n");
                }

                message.append(PovClientText.toText(line));
            }
        }

        return message;
    }
}
