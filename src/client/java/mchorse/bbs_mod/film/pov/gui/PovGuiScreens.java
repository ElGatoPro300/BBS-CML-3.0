package mchorse.bbs_mod.film.pov.gui;

import mchorse.bbs_mod.film.pov.PovClientText;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.mixin.client.PovHandledScreensInvoker;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.util.Identifier;

/** Reuse vanilla registered providers with GUI-owned handlers; never call HandledScreens.open. */
public final class PovGuiScreens
{
    public static HandledScreen<?> create(PovGuiClip clip, PovGuiPlayer player, float tick)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (clip.type.get().equals("minecraft:inventory"))
        {
            player.currentScreenHandler = player.playerScreenHandler;
            return new InventoryScreen(player);
        }
        if (clip.type.get().equals("minecraft:creative_inventory"))
        {
            return new CreativeInventoryScreen(player, client.world.getEnabledFeatures(), PovGuiMetadata.decode(clip.metadata.interpolate(tick, "")).getBoolean("operator_tab"));
        }
        Identifier id = Identifier.tryParse(clip.type.get());
        if (id == null || !id.getNamespace().equals("minecraft") || !Registries.SCREEN_HANDLER.containsId(id))
        {
            return null;
        }
        ScreenHandlerType type = Registries.SCREEN_HANDLER.get(id);
        HandledScreens.Provider provider = PovHandledScreensInvoker.bbs$getPovProvider(type);
        if (provider == null)
        {
            return null;
        }
        ScreenHandler handler = type.create(0, player.getInventory());
        player.currentScreenHandler = handler;
        Screen screen = provider.create(handler, player.getInventory(), PovClientText.resolve(clip.heading.interpolate(tick, PovText.empty())));
        return screen instanceof HandledScreen<?> handled ? handled : null;
    }

    private PovGuiScreens()
    {}
}
