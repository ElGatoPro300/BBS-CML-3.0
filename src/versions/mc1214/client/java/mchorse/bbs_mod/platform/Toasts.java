package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.film.pov.PovTutorialToastText;
import mchorse.bbs_mod.mixin.client.PovAdvancementToastAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeToastAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeToastItemAccessor;
import mchorse.bbs_mod.mixin.client.PovToastManagerAccessor;

import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** What the toasts of the game show. */
public final class Toasts
{
    private Toasts()
    {}

    /** What the toast of an advancement shows, or {@code null}. */
    public static DisplayInfo display(AdvancementToast toast)
    {
        return ((PovAdvancementToastAccessor) toast).bbs$getPovAdvancement().value().display().orElse(null);
    }

    public static Component heading(DisplayInfo display)
    {
        return display.getType().getDisplayName();
    }

    public static boolean isChallenge(DisplayInfo display)
    {
        return display.getType() == AdvancementType.CHALLENGE;
    }

    /** What the recipe that the toast shows at a tick makes. */
    public static ItemStack recipe(RecipeToast toast, int tick, RegistryAccess registries)
    {
        PovRecipeToastAccessor access = (PovRecipeToastAccessor) toast;
        List<?> items = access.bbs$getPovDisplayItems();
        int index = access.bbs$getPovDisplayIndex();

        return index >= 0 && index < items.size() ? ((PovRecipeToastItemAccessor) items.get(index)).bbs$getPovUnlockedItem() : ItemStack.EMPTY;
    }

    /** What the game showed in the toast: it only keeps the lines it cut the text into in some versions. */
    public static Component title(TutorialToast toast)
    {
        return ((PovTutorialToastText) toast).bbs$povTitle();
    }

    public static Component description(TutorialToast toast)
    {
        return ((PovTutorialToastText) toast).bbs$povDescription();
    }

    /** The toasts that are on the screen and the ones that wait. */
    public static PovToastManagerAccessor manager(Minecraft client)
    {
        return (PovToastManagerAccessor) client.getToastManager();
    }
}
