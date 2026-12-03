package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.texture.TextureComposition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureRecipe;
import mchorse.bbs_mod.utils.keyframes.texture.TextureResult;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.resources.LinkUtils;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Makes the texture of a value with layers over it. When one image covers everything it is shown as it is, with no texels to
 * make; a real mix is composed once per recipe into a runtime slot, an animated image with the frame it shows now. What cannot
 * be mixed (a missing file, a video, a call off the render thread) shows the topmost layer from half opacity up.
 */
final class TextureLayerComposer
{
    private record RecipeKey(Link base, List<TextureLayer> layers)
    {
    }

    private final TextureTweenSourceCache sources;
    private final TextureRuntimeSlots slots;
    private final TextureFrames frames;
    /* Which image files have no transparent texel, so they are looked at once */
    private final Map<Link, Boolean> opaque = new HashMap<>();

    TextureLayerComposer(TextureTweenSourceCache sources, TextureRuntimeSlots slots, TextureFrames frames)
    {
        this.sources = sources;
        this.slots = slots;
        this.frames = frames;
    }

    TextureResult compose(ValueLink target, Link below, List<TextureLayer> layers)
    {
        TextureRecipe recipe = TextureRecipe.of(below, layers, this::isOpaque);

        if (recipe.isPlain())
        {
            return new TextureResult(recipe.base(), recipe.base());
        }

        Link mixed = RenderSystem.isOnRenderThread() ? this.mix(target, recipe) : null;

        if (mixed != null)
        {
            return new TextureResult(mixed, recipe.base());
        }

        Link shown = recipe.fallback();

        return new TextureResult(shown, shown);
    }

    void invalidate(Link link)
    {
        this.opaque.keySet().removeIf((known) -> TextureTweenPbr.matchesLinkOrCompanion(known, link));
    }

    void clear()
    {
        this.opaque.clear();
    }

    /** @return the link of the mixed texture, or {@code null} when it cannot be made */
    private Link mix(ValueLink target, TextureRecipe recipe)
    {
        Link below = recipe.base() != null ? recipe.base() : TextureLayerFallbacks.of(target);
        Link base = this.frames.of(below);
        List<TextureLayer> layers = new ArrayList<>();

        if (below != null && base == null)
        {
            return null;
        }

        for (TextureLayer layer : recipe.layers())
        {
            Link image = this.frames.of(layer.image());

            if (image == null)
            {
                return null;
            }

            layers.add(new TextureLayer(image, layer.opacity(), layer.useBelow()));
        }

        RecipeKey key = new RecipeKey(base, layers);
        TextureRuntimeSlots.Slot slot = this.slots.find(key);

        if (slot != null && this.slots.isUploaded(slot))
        {
            return slot.albedoLink;
        }

        List<Link> inputs = new ArrayList<>();
        List<TextureComposition.Source> over = new ArrayList<>();
        TextureComposition.Source under = null;

        if (base != null)
        {
            under = this.read(base, 1F, false);
            inputs.add(LinkUtils.copy(base));

            if (under == null)
            {
                return null;
            }
        }

        for (TextureLayer layer : layers)
        {
            TextureComposition.Source source = this.read(layer.image(), layer.opacity() / (float) TextureLayer.FULL, layer.useBelow());

            if (source == null)
            {
                return null;
            }

            over.add(source);
            inputs.add(LinkUtils.copy(layer.image()));
        }

        Link top = inputs.get(inputs.size() - 1);

        slot = this.slots.acquire(key, inputs, new TextureTweenManager.SourcePair(inputs.get(0), top));
        this.fill(slot, under, over);

        return slot.albedoLink;
    }

    /** The mix has the shape of the image at the bottom, at the resolution of the finest of them all. */
    private void fill(TextureRuntimeSlots.Slot slot, TextureComposition.Source under, List<TextureComposition.Source> over)
    {
        List<TextureComposition.Source> all = new ArrayList<>(over);

        if (under != null)
        {
            all.add(0, under);
        }

        Pixels bottom = all.get(0).albedo();
        int scale = 1;
        boolean normal = false;
        boolean specular = false;

        for (TextureComposition.Source source : all)
        {
            int scaleX = (source.albedo().width + bottom.width - 1) / bottom.width;
            int scaleY = (source.albedo().height + bottom.height - 1) / bottom.height;

            scale = Math.max(scale, Math.max(scaleX, scaleY));
            normal |= source.normal() != null;
            specular |= source.specular() != null;
        }

        slot.ensureScratch(bottom.width * scale, bottom.height * scale, normal, specular);
        TextureComposition.compose(under, over, slot.albedoScratch, slot.normalScratch, slot.specularScratch);
        this.slots.upload(slot);
    }

    /** The pixels of an image and of its maps, or {@code null} when they cannot be read. */
    private TextureComposition.Source read(Link link, float opacity, boolean useBelow)
    {
        if (TextureTweenBridge.isRuntimeLink(link))
        {
            /* A tween, or the frame of an animated image: its pixels are the ones its slot holds */
            TextureRuntimeSlots.Slot slot = this.slots.of(link);

            return slot == null || !slot.isReady() ? null : new TextureComposition.Source(slot.albedoScratch, slot.normalScratch, slot.specularScratch, opacity, useBelow);
        }

        Pixels albedo = this.sources.getPixels(link);

        if (albedo == null)
        {
            return null;
        }

        return new TextureComposition.Source(
            albedo,
            this.sources.getOptionalPixels(TextureTweenPbr.companionLink(link, "_n")),
            this.sources.getOptionalPixels(TextureTweenPbr.companionLink(link, "_s")),
            opacity,
            useBelow
        );
    }

    private boolean isOpaque(Link link)
    {
        /* The caches belong to the render thread */
        if (!RenderSystem.isOnRenderThread())
        {
            return false;
        }

        if (TextureTweenBridge.isRuntimeLink(link))
        {
            TextureRuntimeSlots.Slot slot = this.slots.of(link);

            return slot != null && slot.isOpaque();
        }

        Boolean known = this.opaque.get(link);

        if (known == null)
        {
            /* The whole strip of an animated image: opaque when every frame is */
            Pixels pixels = this.sources.getPixels(link);

            known = pixels != null && TextureComposition.isOpaque(pixels);
            this.opaque.put(LinkUtils.copy(link), known);
        }

        return known;
    }
}
