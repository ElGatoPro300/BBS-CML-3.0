package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.forms.structure.BakedStructure;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

/** The layers the game draws the blocks with, out of the chunks. */
public final class GameLayers
{
    private GameLayers()
    {}

    public static RenderType translucentBlocks()
    {
        return Sheets.translucentBlockItemSheet();
    }

    public static RenderType ofBlock(BlockState state)
    {
        return BakedStructure.getEntityLayer(ItemBlockRenderTypes.getChunkRenderType(state).sortOnUpload());
    }

    public static RenderType waterMask()
    {
        return RenderTypes.waterMask();
    }

    public static RenderType armor(Identifier texture)
    {
        return RenderTypes.armorCutoutNoCull(texture);
    }

    public static boolean isTranslucent(BlockState state)
    {
        return ItemBlockRenderTypes.getChunkRenderType(state) == ChunkSectionLayer.TRANSLUCENT;
    }
}
