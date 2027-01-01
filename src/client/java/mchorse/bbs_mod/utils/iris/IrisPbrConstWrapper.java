package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.modifiers.pbr.PbrValues;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/**
 * Tracked stand-in for a synthetic PBR albedo variant (see {@code TextureManager#getVariant}):
 * registered with Iris's texture tracker under the variant's GL id so {@link IrisPbrConstLoader}
 * serves LabPBR specular and relief normal maps matching {@link #values}.
 *
 * <p>Adapted from BBS FS (https://github.com/Wemppy4/bbs-fs), Copyright (c) 2025 McHorse, Copyright (c) 2026 Wemppy, MIT; see licenses/bbs-fs.md.</p>
 */
public class IrisPbrConstWrapper extends AbstractTexture
{
    public final Link albedo;
    public final int glId;
    public final PbrValues values;

    public IrisPbrConstWrapper(Link albedo, int glId, PbrValues values)
    {
        this.albedo = albedo;
        this.glId = glId;
        this.values = values;
    }

    /* Only some versions of the game ask for it */
    public void load(ResourceManager manager) throws IOException
    {}

    @Override
    public int getId()
    {
        return this.glId;
    }

    @Override
    public void close()
    {
        /* The albedo variant texture is owned and deleted by TextureManager. */
    }
}
