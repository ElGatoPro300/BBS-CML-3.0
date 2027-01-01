package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.mixin.client.PovHandledScreensInvoker;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

/** Reuse vanilla registered providers with GUI-owned handlers; never call HandledScreens.open. */
public final class PovGuiScreens
{
    public static Screen create(PovGuiClip clip, PovGuiPlayer player, float tick)
    {
        Minecraft client = Minecraft.getInstance();
        if (clip.type.get().equals("minecraft:game_mode"))
        {
            return new PovGuiModeScreen();
        }
        if (clip.type.get().equals("minecraft:horse"))
        {
            return PovGuiMountAdapter.create(player, PovGuiMetadata.decode(clip.metadata.interpolate(tick, "")));
        }
        if (clip.type.get().equals("minecraft:book") || clip.type.get().equals("minecraft:book_edit"))
        {
            return PovGuiBookAdapter.create(clip.book.state(tick), player, clip.type.get().equals("minecraft:book_edit"));
        }
        if (clip.type.get().equals("minecraft:inventory"))
        {
            player.containerMenu = player.inventoryMenu;
            return new InventoryScreen(player);
        }
        if (clip.type.get().equals("minecraft:creative_inventory"))
        {
            return new CreativeModeInventoryScreen(player, client.level.enabledFeatures(), Tags.getBoolean(PovGuiMetadata.decode(clip.metadata.interpolate(tick, "")), "operator_tab"));
        }
        Identifier id = Identifier.tryParse(clip.type.get());
        if (id == null || !id.getNamespace().equals("minecraft") || !BuiltInRegistries.MENU.containsKey(id))
        {
            return null;
        }
        MenuType type = GameRegistries.value(BuiltInRegistries.MENU, id);
        MenuScreens.ScreenConstructor provider = PovHandledScreensInvoker.bbs$getPovProvider(type);
        if (provider == null)
        {
            return null;
        }
        AbstractContainerMenu handler = type.create(0, player.getInventory());
        player.containerMenu = handler;
        return provider.create(handler, player.getInventory(), PovClientText.resolve(clip.heading.interpolate(tick, PovText.empty())));
    }

    private PovGuiScreens()
    {}
}
