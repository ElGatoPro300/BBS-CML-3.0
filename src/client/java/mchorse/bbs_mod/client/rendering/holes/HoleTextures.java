package mchorse.bbs_mod.client.rendering.holes;

import mchorse.bbs_mod.modifiers.geometry.mesh.HolePicture;

import java.util.LinkedHashMap;
import java.util.Map;

/** The pictures of the holes of the last things that were drawn, in the memory of the graphics card. One that is forgotten is freed once no draw that waits has it. Render thread only. */
public final class HoleTextures
{
    private static final int MOST = 128;

    private static final Map<HolePicture, HoleTexture> KNOWN = new LinkedHashMap<>(MOST, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<HolePicture, HoleTexture> eldest)
        {
            return this.size() > MOST;
        }
    };

    private HoleTextures()
    {}

    public static HoleTexture of(HolePicture picture)
    {
        return KNOWN.computeIfAbsent(picture, HoleTexture::new);
    }
}
