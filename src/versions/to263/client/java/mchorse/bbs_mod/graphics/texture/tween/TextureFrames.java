package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.texture.AnimatedTexture;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import org.lwjgl.opengl.GL11;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Animated images ({@code .mcmeta}) as something that can be mixed. Their file is a strip of frames, so what is mixed is the
 * frame on screen: it is cut out of the strip (and out of the strips of its maps) into a runtime slot of its own, which every
 * mix and tween reads as any other image.
 */
final class TextureFrames
{
    private record FrameKey(Link link, int frame)
    {
    }

    private final TextureTweenSourceCache sources;
    private final TextureRuntimeSlots slots;
    /* Which images have an animation, so their files are looked for once */
    private final Map<Link, Boolean> animated = new HashMap<>();

    TextureFrames(TextureTweenSourceCache sources, TextureRuntimeSlots slots)
    {
        this.sources = sources;
        this.slots = slots;
    }

    /**
     * @return the image itself when it is not animated, the runtime texture of the frame shown now when it is, or {@code null}
     * when that frame cannot be read. To be called on the render thread
     */
    Link of(Link link)
    {
        if (link == null || TextureTweenBridge.isRuntimeLink(link) || !this.isAnimated(link))
        {
            return link;
        }

        TextureManager textures = BBSModClient.getTextures();
        AnimatedTexture animation = this.animation(textures, link);
        Pixels strip = animation == null ? null : this.sources.getPixels(link);

        if (strip == null)
        {
            return null;
        }

        int frame = animation.getFrame(textures.getAnimationTick());
        FrameKey key = new FrameKey(LinkUtils.copy(link), frame);
        TextureRuntimeSlots.Slot slot = this.slots.find(key);

        if (slot != null && this.slots.isUploaded(slot))
        {
            return slot.albedoLink;
        }

        Texture size = animation.textures.get(frame);
        Pixels normal = this.sources.getOptionalPixels(TextureTweenPbr.companionLink(link, "_n"));
        Pixels specular = this.sources.getOptionalPixels(TextureTweenPbr.companionLink(link, "_s"));

        slot = this.slots.acquire(key, List.of(key.link()), new TextureTweenManager.SourcePair(key.link(), key.link()));
        slot.ensureScratch(size.width, size.height, normal != null, specular != null);
        cut(strip, strip, frame, size, slot.albedoScratch);

        if (normal != null)
        {
            cut(normal, strip, frame, size, slot.normalScratch);
        }

        if (specular != null)
        {
            cut(specular, strip, frame, size, slot.specularScratch);
        }

        this.slots.upload(slot);

        return slot.albedoLink;
    }

    /** @return the width and height of one frame of an animated image, or {@code null} for an image that is not */
    int[] frameSize(Link link)
    {
        AnimatedTexture animation = this.isAnimated(link) ? this.animation(BBSModClient.getTextures(), link) : null;
        Texture first = animation == null || animation.textures.isEmpty() ? null : animation.textures.get(0);

        return first == null ? null : new int[] {first.width, first.height};
    }

    void invalidate(Link link)
    {
        this.animated.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.animated.clear();
    }

    private boolean isAnimated(Link link)
    {
        Boolean known = this.animated.get(link);

        if (known == null)
        {
            try (InputStream stream = BBSMod.getProvider().getAsset(new Link(link.source, link.path + ".mcmeta")))
            {
                known = stream != null;
            }
            catch (Exception e)
            {
                known = false;
            }

            this.animated.put(LinkUtils.copy(link), known);
        }

        return known;
    }

    private AnimatedTexture animation(TextureManager textures, Link link)
    {
        AnimatedTexture animation = textures.animatedTextures.get(link);

        if (animation == null)
        {
            /* Loading binds textures, and this may happen in the middle of a draw */
            int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            textures.getTexture(link);
            GlState.rebindTexture(bound);
            animation = textures.animatedTextures.get(link);
        }

        return animation;
    }

    /**
     * Cuts a frame out of a strip. A map that is a strip like the color one is cut at the same place, at its own resolution; one
     * that is a single image is taken whole for every frame.
     */
    private static void cut(Pixels source, Pixels strip, int frame, Texture size, Pixels destination)
    {
        boolean isStrip = (long) source.height * strip.width == (long) strip.height * source.width;
        float scale = isStrip ? source.width / (float) strip.width : 0F;
        int width = isStrip ? Math.max(1, Math.round(size.width * scale)) : source.width;
        int height = isStrip ? Math.max(1, Math.round(size.height * scale)) : source.height;
        int top = isStrip ? frame * height : 0;

        for (int y = 0; y < destination.height; y++)
        {
            for (int x = 0; x < destination.width; x++)
            {
                destination.setRgba(x, y, source.getRgba(x * width / destination.width, top + y * height / destination.height));
            }
        }
    }
}
