package mchorse.bbs_mod.forms.renderers.outline.geometry;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Identifier;

/**
 * The atlases of the game that the models of block entities and items draw their sprites from (chests, beds, signs, shulker boxes, banners, shields, pots, armor trims, blocks): a
 * model part that is drawn with one has the UV of its own texture, not the ones of the atlas, so the texels of the atlas say nothing about its cuboids. Render thread only.
 */
final class OutlineAtlases
{
    private static final Identifier[] ATLASES = {
        SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE, TexturedRenderLayers.CHEST_ATLAS_TEXTURE, TexturedRenderLayers.BEDS_ATLAS_TEXTURE, TexturedRenderLayers.SIGNS_ATLAS_TEXTURE,
        TexturedRenderLayers.SHULKER_BOXES_ATLAS_TEXTURE, TexturedRenderLayers.BANNER_PATTERNS_ATLAS_TEXTURE, TexturedRenderLayers.SHIELD_PATTERNS_ATLAS_TEXTURE,
        TexturedRenderLayers.DECORATED_POT_ATLAS_TEXTURE, TexturedRenderLayers.ARMOR_TRIMS_ATLAS_TEXTURE
    };

    private OutlineAtlases()
    {}

    /** @return whether the GL texture is one of these atlases */
    static boolean isAtlas(int texture)
    {
        if (texture <= 0)
        {
            return false;
        }

        for (Identifier id : ATLASES)
        {
            SpriteAtlasTexture atlas = MinecraftClient.getInstance().getBakedModelManager().getAtlas(id);

            if (atlas != null && atlas.getGlId() == texture)
            {
                return true;
            }
        }

        return false;
    }
}
