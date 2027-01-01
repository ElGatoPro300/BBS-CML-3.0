package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovAdvancementToastAccessor;
import mchorse.bbs_mod.mixin.client.PovRecipeToastAccessor;

import net.minecraft.advancements.DisplayInfo;
import net.minecraft.advancements.FrameType;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.List;

/** What the toasts of the game show. */
public final class Toasts
{
    private Toasts()
    {}

    /** What the toast of an advancement shows, or {@code null}. */
    public static DisplayInfo display(AdvancementToast toast)
    {
        return ((PovAdvancementToastAccessor) toast).bbs$getPovAdvancement().getDisplay();
    }

    public static Component heading(DisplayInfo display)
    {
        return Component.translatable("advancements.toast." + display.getFrame().getName());
    }

    public static boolean isChallenge(DisplayInfo display)
    {
        return display.getFrame() == FrameType.CHALLENGE;
    }

    /** What the recipe that the toast shows at a tick makes. */
    public static ItemStack recipe(RecipeToast toast, int tick, RegistryAccess registries)
    {
        List<Recipe<?>> recipes = ((PovRecipeToastAccessor) toast).bbs$getPovRecipes();

        return recipes.isEmpty() ? ItemStack.EMPTY : recipes.get(Math.floorMod(tick / 20, recipes.size())).getResultItem(registries);
    }
}
