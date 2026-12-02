package mchorse.bbs_mod.effects.pbr.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.modifiers.material.MaterialTable;
import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;

/**
 * Shared client adapter that binds an Iris-tracked PBR albedo variant whenever a {@link MaterialTable}
 * resolves non-neutral LabPBR channels and an Iris shader pack is active. Zero overhead when
 * shaders are off or PBR values are neutral.
 */
public final class FormPbrBinder
{
    private FormPbrBinder()
    {}

    /**
     * A draw with no texture to bind must not be left with whatever the unit held (the atlas of the text of a label drawn earlier in the frame showed up on a model): it gets the error
     * texture, as binding a missing link always did before this class took the binding over.
     */
    private static void bindMissing()
    {
        BBSModClient.getTextures().bindTexture(BBSModClient.getTextures().getError());
    }

    public static void bindTexture(Link link, MaterialTable table, int ownerId, String materialName, String boneName)
    {
        if (link == null)
        {
            bindMissing();

            return;
        }

        if (table == null || !BBSRendering.isIrisShadersEnabled())
        {
            BBSModClient.getTextures().bindTexture(link);

            return;
        }

        PbrValues values = table.resolve(materialName, boneName);

        if (values.isNeutral())
        {
            BBSModClient.getTextures().bindTexture(link);

            return;
        }

        /* Share one albedo variant across bones when the bone has no per-limb override. */
        PbrValues baseMaterial = boneName == null || boneName.isEmpty() ? values : table.resolve(materialName, null);
        String material = materialName == null ? "" : materialName;
        String slot = values.equals(baseMaterial) ? material : material + "|" + boneName;

        bindResolved(link, values, ownerId, slot);
    }

    public static void bindResolved(Link link, PbrValues values, int ownerId, String slotKey)
    {
        if (link == null)
        {
            bindMissing();

            return;
        }

        TextureManager textures = BBSModClient.getTextures();

        if (values == null || values.isNeutral() || !BBSRendering.isIrisShadersEnabled())
        {
            textures.bindTexture(link);

            return;
        }

        String variantKey = "pbr:" + ownerId + ":" + (slotKey == null ? "" : slotKey);
        Texture variant = textures.getVariant(link, variantKey);

        if (variant == null || variant == textures.getError())
        {
            textures.bindTexture(link);

            return;
        }

        BBSRendering.trackPbrVariant(variant, link, values);
        textures.bindTexture(variant);

        /* A framebuffer form being filled finds the PBR of what is bound by the link of the texture (TextureManager#bindTexture), and a variant is bound by itself: its specular and normal are the
         * ones Iris now keeps for it (the values of the Material modifier) and the _n of the texture, so the buffer takes those */
        if (FramebufferEmission.filling())
        {
            FramebufferEmission.claimVariant(variant.id, link);
        }
    }
}
