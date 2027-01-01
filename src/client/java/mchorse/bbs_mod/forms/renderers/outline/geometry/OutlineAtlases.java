package mchorse.bbs_mod.forms.renderers.outline.geometry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * The atlases of the game that the models of block entities and items draw their sprites from (chests, beds, signs, shulker boxes, banners, shields, pots, armor trims, blocks): a
 * model part that is drawn with one has the UV of its own texture, not the ones of the atlas, so the texels of the atlas say nothing about its cuboids. Render thread only.
 */
final class OutlineAtlases
{
    private static final ResourceLocation[] ATLASES = {
        TextureAtlas.LOCATION_BLOCKS, Sheets.CHEST_SHEET, Sheets.BED_SHEET, Sheets.SIGN_SHEET,
        Sheets.SHULKER_SHEET, Sheets.BANNER_SHEET, Sheets.SHIELD_SHEET,
        Sheets.DECORATED_POT_SHEET, Sheets.ARMOR_TRIMS_SHEET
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

        for (ResourceLocation id : ATLASES)
        {
            TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(id);

            if (atlas != null && atlas.getId() == texture)
            {
                return true;
            }
        }

        return false;
    }
}
