package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.platform.TextureBinds;

import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The atlases of the game that the models of block entities and items draw their sprites from (chests, beds, signs, shulker boxes, banners, shields, pots, armor trims, blocks): a
 * model part that is drawn with one has the UV of its own texture, not the ones of the atlas, so the texels of the atlas say nothing about its cuboids. Render thread only.
 */
final class OutlineAtlases
{
    private static final Identifier[] ATLASES = {
        TextureAtlas.LOCATION_BLOCKS, TextureBinds.ITEMS, Sheets.CHEST_SHEET,
        Identifier.withDefaultNamespace("textures/atlas/beds.png"),
        Identifier.withDefaultNamespace("textures/atlas/signs.png"),
        Sheets.SHULKER_SHEET, Sheets.BANNER_SHEET, Sheets.SHIELD_SHEET,
        Sheets.DECORATED_POT_SHEET,
        Identifier.withDefaultNamespace("textures/atlas/armor_trims.png")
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
            if (TextureBinds.isAtlas(id, texture))
            {
                return true;
            }
        }

        return false;
    }
}
