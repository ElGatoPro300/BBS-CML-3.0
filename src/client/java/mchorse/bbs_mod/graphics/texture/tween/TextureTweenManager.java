package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureResult;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBlender;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenSettings;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;
import java.util.Objects;

/** Runtime textures: the tweens of the texture track and the mixes of the layers laid over a texture.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class TextureTweenManager implements TextureTweenBridge.Evaluator
{
    private static final int QUANTIZE_STEPS = 240;

    private static final TextureTweenManager INSTANCE = new TextureTweenManager();

    private final TextureTweenSourceCache sourceCache = new TextureTweenSourceCache();
    private final ModelTextureCoordinateCache coordinateCache = new ModelTextureCoordinateCache();
    private final TextureRuntimeSlots slots = new TextureRuntimeSlots();
    private final TextureLayerComposer composer = new TextureLayerComposer(this.sourceCache, this.slots);

    public record SourcePair(Link sourceA, Link sourceB)
    {}

    private record SlotKey(Link a, Link b, int settingsHash, String modelId, int progress)
    {}

    private TextureTweenManager()
    {}

    public static TextureTweenManager get()
    {
        return INSTANCE;
    }

    public static void initialize()
    {
        TextureTweenBridge.setEvaluator(INSTANCE);
    }

    public static boolean isRuntimeLink(Link link)
    {
        return TextureTweenBridge.isRuntimeLink(link);
    }

    public SourcePair getSourcesForRuntimeLink(Link link)
    {
        return this.slots.recoveryOf(link);
    }

    /** A copy of the pixels of a runtime texture, which the caller deletes, or {@code null}. */
    public Pixels copyPixels(Link link)
    {
        return RenderSystem.isOnRenderThread() ? this.slots.copyPixels(link) : null;
    }

    /** A frame owns its returned textures until all deferred and detached passes complete. */
    public void beginFrame()
    {
        this.slots.beginFrame();
    }

    @Override
    public TextureResult compose(ValueLink target, Link below, List<TextureLayer> layers)
    {
        return this.composer.compose(target, below, layers);
    }

    @Override
    public Link recoverPersistentSource(Link link, Link preferred, Link fallback)
    {
        if (!isRuntimeLink(link))
        {
            return link;
        }

        SourcePair pair = this.getSourcesForRuntimeLink(link);

        if (pair != null)
        {
            if (pair.sourceA() != null && !isRuntimeLink(pair.sourceA()))
            {
                return pair.sourceA();
            }

            if (pair.sourceB() != null && !isRuntimeLink(pair.sourceB()))
            {
                return pair.sourceB();
            }
        }

        if (preferred != null && !isRuntimeLink(preferred))
        {
            return preferred;
        }

        if (fallback != null && !isRuntimeLink(fallback))
        {
            return fallback;
        }

        return null;
    }

    public TextureCoordinates getModelCoordinates(ModelForm modelForm, int width, int height)
    {
        return this.coordinateCache.getForModel(modelForm, width, height);
    }

    public Pixels getSourcePixels(Link link)
    {
        return this.sourceCache.getPixels(link);
    }

    @Override
    public Link getTween(Link a, Link b, float x, Keyframe<?> keyframe, ModelForm activeForm)
    {
        float progress = clamp01(x);

        if (a == null && b == null)
        {
            return null;
        }

        if (a == null)
        {
            return progress >= 1F ? b : null;
        }

        if (b == null)
        {
            return progress <= 0F ? a : null;
        }

        TextureTweenSettings settings = TextureTweenSettings.of(keyframe);

        if (settings == null || settings.getMode() == TextureTweenMode.DIRECT_REPLACEMENT)
        {
            return progress >= 1F ? b : a;
        }

        int mode = settings.getMode();
        boolean nonReplaceDissipation = mode == TextureTweenMode.DISSIPATION && !settings.isReplace();

        if (Objects.equals(a, b) && !nonReplaceDissipation)
        {
            return a;
        }

        if (!RenderSystem.isOnRenderThread())
        {
            return progress >= 1F ? b : a;
        }

        if (nonReplaceDissipation)
        {
            if (!settings.isReverse() && progress <= 0F)
            {
                return a;
            }

            if (settings.isReverse() && progress >= 1F)
            {
                return b;
            }
        }
        else
        {
            if (progress <= 0F)
            {
                return a;
            }

            if (progress >= 1F)
            {
                return b;
            }
        }

        Pixels pixelsA = this.sourceCache.getPixels(a);
        Pixels pixelsB = this.sourceCache.getPixels(b);

        if (pixelsA == null || pixelsB == null)
        {
            return progress >= 1F ? b : a;
        }

        String modelId = mode == TextureTweenMode.DISSIPATION && activeForm != null ? activeForm.model.get() : "";
        int settingsHash = settings.valueHash();
        int quantizedStep = Math.round(progress * QUANTIZE_STEPS);
        progress = quantizedStep / (float) QUANTIZE_STEPS;
        SlotKey key = new SlotKey(a, b, settingsHash, modelId == null ? "" : modelId, quantizedStep);
        TextureRuntimeSlots.Slot slot = this.slots.acquire(key, List.of(a, b), new SourcePair(a, b));

        if (this.slots.isUploaded(slot))
        {
            return slot.albedoLink;
        }

        int width = Math.max(pixelsA.width, pixelsB.width);
        int height = Math.max(pixelsA.height, pixelsB.height);

        Pixels normalA = this.sourceCache.getOptionalPixels(TextureTweenPbr.companionLink(a, "_n"));
        Pixels normalB = this.sourceCache.getOptionalPixels(TextureTweenPbr.companionLink(b, "_n"));
        Pixels specularA = this.sourceCache.getOptionalPixels(TextureTweenPbr.companionLink(a, "_s"));
        Pixels specularB = this.sourceCache.getOptionalPixels(TextureTweenPbr.companionLink(b, "_s"));

        boolean needNormal = normalA != null || normalB != null;
        boolean needSpecular = specularA != null
            || specularB != null
            || (settings.isFlash() && settings.isPbrGlow() && settings.getPbrGlowStrength() > 0F);

        slot.ensureScratch(width, height, needNormal, needSpecular);

        int seed = Objects.hash(a, b);
        TextureCoordinates coordinates = mode == TextureTweenMode.DISSIPATION && activeForm != null
            ? this.coordinateCache.getForModel(activeForm, width, height)
            : null;

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            TextureTweenBlender.blendColor(pixelsA, pixelsB, slot.albedoScratch, progress, settings);
        }
        else if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            TextureTweenBlender.blendPixelDissolve(pixelsA, pixelsB, slot.albedoScratch, progress, settings, seed);
        }
        else if (mode == TextureTweenMode.DISSIPATION)
        {
            TextureTweenBlender.blendDissipation(pixelsA, pixelsB, slot.albedoScratch, progress, settings, seed, coordinates);
        }

        if (slot.normalScratch != null)
        {
            TextureTweenPbr.blendNormal(normalA, normalB, slot.albedoScratch, slot.normalScratch, progress, settings, seed, coordinates);
        }

        if (slot.specularScratch != null)
        {
            TextureTweenPbr.blendSpecular(specularA, specularB, pixelsA, pixelsB, slot.albedoScratch, slot.specularScratch, progress, settings, seed, coordinates);
        }

        this.slots.upload(slot);

        return slot.albedoLink;
    }

    public void invalidateLink(Link link)
    {
        if (link == null)
        {
            return;
        }

        this.sourceCache.invalidate(link);
        this.sourceCache.invalidate(TextureTweenPbr.companionLink(link, "_n"));
        this.sourceCache.invalidate(TextureTweenPbr.companionLink(link, "_s"));
        this.composer.invalidate(link);

        if (RenderSystem.isOnRenderThread())
        {
            this.slots.invalidate(link);
        }
    }

    public void invalidateAll()
    {
        this.sourceCache.clear();
        this.coordinateCache.clear();
        this.composer.clear();
        this.slots.clear();
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
