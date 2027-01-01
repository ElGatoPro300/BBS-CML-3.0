package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovAdvancementToastAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeToastAccessor;
import mchorse.bbs_mod.mixin.client.PovToastManagerAccessor;
import mchorse.bbs_mod.mixin.client.PovTutorialToastAccessor;

import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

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
        List<RecipeHolder<?>> recipes = ((PovRecipeToastAccessor) toast).bbs$getPovRecipes();

        return recipes.isEmpty() ? ItemStack.EMPTY : recipes.get(Math.floorMod(tick / 20, recipes.size())).value().getResultItem(registries);
    }

    /** What the game showed in the toast: it only keeps the lines it cut the text into in some versions. */
    public static Component title(TutorialToast toast)
    {
        return ((PovTutorialToastAccessor) toast).bbs$getPovTutorialTitle();
    }

    public static Component description(TutorialToast toast)
    {
        return ((PovTutorialToastAccessor) toast).bbs$getPovTutorialDescription();
    }

    /** The toasts that are on the screen and the ones that wait. */
    public static PovToastManagerAccessor manager(Minecraft client)
    {
        return (PovToastManagerAccessor) client.getToasts();
    }
}
