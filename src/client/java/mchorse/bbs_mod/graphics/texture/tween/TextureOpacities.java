package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.TextureOpacity;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Which texels of the images can be seen, each read once from its file. A texture made at run time (a transition, some layers) gives the ones of the images it is
 * made from, so it is the same in all of its steps; an animated one, what is seen in any of its frames.
 */
final class TextureOpacities
{
    private final TextureTweenSourceCache sources;
    private final TextureFrames frames;
    private final TextureRuntimeSlots slots;
    /* Empty for an image that cannot be read */
    private final Map<Link, Optional<TextureOpacity>> known = new HashMap<>();

    TextureOpacities(TextureTweenSourceCache sources, TextureFrames frames, TextureRuntimeSlots slots)
    {
        this.sources = sources;
        this.frames = frames;
        this.slots = slots;
    }

    /** @return the images a texture shows, or an empty list when it cannot be told */
    List<TextureOpacity> of(Link link)
    {
        List<TextureOpacity> images = new ArrayList<>();

        return RenderSystem.isOnRenderThread() && this.gather(link, images) ? images : List.of();
    }

    private boolean gather(Link link, List<TextureOpacity> out)
    {
        if (!TextureTweenManager.isRuntimeLink(link))
        {
            /* A texel of a linear one is mixed with the ones around it */
            TextureOpacity image = BBSModClient.getTextures().getTexture(link).isLinear() ? null : this.known.computeIfAbsent(LinkUtils.copy(link), (key) -> Optional.ofNullable(this.read(key))).orElse(null);

            if (image != null && !out.contains(image))
            {
                out.add(image);
            }

            return image != null;
        }

        TextureRuntimeSlots.Slot slot = this.slots.of(link);

        if (slot == null || !slot.isReady())
        {
            return false;
        }

        List<TextureOpacity> images = new ArrayList<>();

        for (Link input : slot.getInputs())
        {
            /* A side of a transition with no image */
            if (input != null && !this.gather(input, images))
            {
                return false;
            }
        }

        /* All of the mixes keep each texel in its place; one that did not would show where its images do not */
        if (images.isEmpty() || !slot.opacity().isWithin(images))
        {
            return false;
        }

        images.stream().filter((image) -> !out.contains(image)).forEach(out::add);

        return true;
    }

    private TextureOpacity read(Link link)
    {
        Pixels pixels = this.sources.getPixels(link);

        if (pixels == null)
        {
            return null;
        }

        int[] frame = this.frames.frameSize(link);

        return TextureOpacity.of(frame == null ? pixels.width : frame[0], frame == null ? pixels.height : frame[1], pixels.width, pixels.height, pixels::getRgba);
    }

    void invalidate(Link link)
    {
        this.known.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.known.clear();
    }
}
