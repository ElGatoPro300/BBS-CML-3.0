package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** The layers the game draws the blocks with, out of the chunks. */
public final class GameLayers
{
    private GameLayers()
    {}

    public static RenderType translucentBlocks()
    {
        return Sheets.translucentBlockItemSheet();
    }

    public static RenderType waterMask()
    {
        return RenderTypes.waterMask();
    }

    public static RenderType armor(Identifier texture)
    {
        return RenderTypes.armorCutoutNoCull(texture);
    }
}
