package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/** The layers of the game that BBS draws with. */
public final class GameLayers
{
    private GameLayers()
    {}

    /** The one of the translucent blocks and of the items, sorted. */
    public static RenderType translucentBlocks()
    {
        return Sheets.translucentCullBlockSheet();
    }

    /** The one of a block that is drawn on its own. */
    public static RenderType ofBlock(BlockState state)
    {
        return ItemBlockRenderTypes.getRenderType(state, false);
    }

    /** A translucent texture, seen only from the front. */
    public static RenderType translucentCull(ResourceLocation texture)
    {
        return RenderType.entityTranslucentCull(texture);
    }

    /** The program of {@link #translucentCull}. */
    public static RenderStateShard.ShaderStateShard translucentCullProgram()
    {
        return RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER;
    }
}
