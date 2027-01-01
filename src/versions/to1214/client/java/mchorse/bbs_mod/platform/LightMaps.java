package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;

/** The textures of the light and of the overlay (the red of a hit), for what the mod draws by itself. */
public final class LightMaps
{
    private LightMaps()
    {}

    public static void beginLight()
    {
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
    }

    public static void endLight()
    {
        Minecraft.getInstance().gameRenderer.lightTexture().turnOffLightLayer();
    }

    public static void beginOverlay()
    {
        Minecraft.getInstance().gameRenderer.overlayTexture().setupOverlayColor();
    }

    public static void endOverlay()
    {
        Minecraft.getInstance().gameRenderer.overlayTexture().teardownOverlayColor();
    }
}
