package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.keyframes.texture.WaveSilhouette;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** The outlines custom waves grow as, each read once from its image; an animated image gives its first frame. */
final class WaveSilhouettes
{
    private final TextureTweenSourceCache sources;
    private final TextureFrames frames;
    /* Empty for an image with no outline to give, so its texels are walked once */
    private final Map<Link, Optional<WaveSilhouette>> outlines = new HashMap<>();

    WaveSilhouettes(TextureTweenSourceCache sources, TextureFrames frames)
    {
        this.sources = sources;
        this.frames = frames;
    }

    /** @return {@code null} when the image cannot be read or no texel of it counts */
    WaveSilhouette of(Link image)
    {
        Optional<WaveSilhouette> known = this.outlines.get(image);

        if (known == null)
        {
            /* Reading an animation loads its texture */
            if (!RenderSystem.isOnRenderThread())
            {
                return null;
            }

            known = Optional.ofNullable(this.read(image));
            this.outlines.put(LinkUtils.copy(image), known);
        }

        return known.orElse(null);
    }

    void invalidate(Link link)
    {
        this.outlines.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.outlines.clear();
    }

    private WaveSilhouette read(Link image)
    {
        Pixels pixels = this.sources.getPixels(image);

        if (pixels == null)
        {
            return null;
        }

        int width = pixels.width;
        int height = pixels.height;
        int[] frame = this.frames.frameSize(image);

        if (frame != null)
        {
            width = Math.min(width, frame[0]);
            height = Math.min(height, frame[1]);
        }

        return WaveSilhouette.of(width, height, pixels::getRgba);
    }
}
