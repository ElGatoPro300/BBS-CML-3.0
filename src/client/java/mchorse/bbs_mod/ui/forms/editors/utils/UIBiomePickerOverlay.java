package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Opens a shared biome selection overlay populated from the active client world registry.
 */
public final class UIBiomePickerOverlay
{
    public static void open(UIContext context, String currentBiome, Consumer<String> callback)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.world == null || context == null)
        {
            return;
        }

        Registry<Biome> registry = mc.world.getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        List<String> biomes = new ArrayList<>();

        registry.getIds().forEach((id) -> biomes.add(id.toString()));
        biomes.sort(String::compareToIgnoreCase);

        UIListOverlayPanel overlay = new UIListOverlayPanel(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_BIOME, callback);

        overlay.addValues(biomes);

        if (currentBiome != null && !currentBiome.isEmpty())
        {
            overlay.setValue(currentBiome);
        }

        UIOverlay.addOverlay(context, overlay, 0.35F, 0.5F);
    }

    private UIBiomePickerOverlay()
    {}
}
