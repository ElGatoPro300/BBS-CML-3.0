package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;

/** The layers of the sprites of the trims, which are textures of their own since 26.3. */
public final class TrimLayers
{
    private TrimLayers()
    {}

    /** The layer the trims of the armor are drawn with. */
    public static RenderType of(boolean decal)
    {
        return Sheets.armorTrimsSheet(decal);
    }
}
