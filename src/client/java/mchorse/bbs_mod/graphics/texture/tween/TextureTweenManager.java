package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.texture.TextureManager;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBlender;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenSettings;
import mchorse.bbs_mod.utils.resources.Pixels;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Runtime texture tweening cache and GPU texture uploader.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class TextureTweenManager implements TextureTweenBridge.Evaluator
{
    public static final String SOURCE = TextureTweenBridge.SOURCE;
    public static final String PATH_PREFIX = TextureTweenBridge.PATH_PREFIX;

    private static final int MAX_ENTRIES = 64;
    private static final int MAX_RETIRED_LINKS = MAX_ENTRIES * 6;
    private static final long TTL_NANOS = 15_000_000_000L;
    private static final int QUANTIZE_STEPS = 240;

    private static final TextureTweenManager INSTANCE = new TextureTweenManager();

    private final TextureTweenSourceCache sourceCache = new TextureTweenSourceCache();
    private final ModelTextureCoordinateCache coordinateCache = new ModelTextureCoordinateCache();
    private final Map<SlotKey, TweenSlot> slots = new LinkedHashMap<>();
    private final Map<Link, SourcePair> sourcesByRuntimeLink = new LinkedHashMap<>();
    private final Map<Link, SourcePair> retiredSources = new LinkedHashMap<>(16, 0.75F, true);
    private long nextSlotId = 1L;
    private long lastCleanupNanos;
    private long frame;

    public record SourcePair(Link sourceA, Link sourceB)
    {}

    private record SlotKey(Link a, Link b, int settingsHash, String modelId, int progress)
    {}

    private static final class TweenSlot
    {
        private final Link albedoLink;
        private final Link normalLink;
        private final Link specularLink;
        private Pixels albedoScratch;
        private Pixels normalScratch;
        private Pixels specularScratch;
        private int width;
        private int height;
        private int lastQuantizedStep = Integer.MIN_VALUE;
        private int lastSettingsHash;
        private long lastUsedNanos;
        private long lastUsedFrame;

        private TweenSlot(long id)
        {
            String base = PATH_PREFIX + "slot_" + id;

            this.albedoLink = new Link(SOURCE, base + ".png");
            this.normalLink = new Link(SOURCE, base + "_n.png");
            this.specularLink = new Link(SOURCE, base + "_s.png");
        }

        private void ensureScratch(int width, int height, boolean needNormal, boolean needSpecular)
        {
            if (this.albedoScratch == null || this.width != width || this.height != height)
            {
                this.deleteScratch();
                this.width = width;
                this.height = height;
                this.albedoScratch = Pixels.fromSize(width, height);
            }

            if (needNormal && this.normalScratch == null)
            {
                this.normalScratch = Pixels.fromSize(width, height);
            }
            else if (!needNormal && this.normalScratch != null)
            {
                this.normalScratch.delete();
                this.normalScratch = null;
            }

            if (needSpecular && this.specularScratch == null)
            {
                this.specularScratch = Pixels.fromSize(width, height);
            }
            else if (!needSpecular && this.specularScratch != null)
            {
                this.specularScratch.delete();
                this.specularScratch = null;
            }
        }

        private void deleteScratch()
        {
            if (this.albedoScratch != null)
            {
                this.albedoScratch.delete();
                this.albedoScratch = null;
            }

            if (this.normalScratch != null)
            {
                this.normalScratch.delete();
                this.normalScratch = null;
            }

            if (this.specularScratch != null)
            {
                this.specularScratch.delete();
                this.specularScratch = null;
            }
        }
    }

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
        SourcePair active = this.sourcesByRuntimeLink.get(link);
        return active == null ? this.retiredSources.get(link) : active;
    }

    /** A frame owns its returned textures until all deferred and detached passes complete. */
    public void beginFrame()
    {
        this.frame++;
        this.trimSlots(MAX_ENTRIES);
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

        long now = System.nanoTime();
        this.cleanupExpired(now);

        String modelId = mode == TextureTweenMode.DISSIPATION && activeForm != null ? activeForm.model.get() : "";
        int settingsHash = settings.valueHash();
        int quantizedStep = Math.round(progress * QUANTIZE_STEPS);
        progress = quantizedStep / (float) QUANTIZE_STEPS;
        SlotKey key = new SlotKey(a, b, settingsHash, modelId == null ? "" : modelId, quantizedStep);
        TweenSlot slot = this.getOrCreateSlot(key, now);

        TextureManager textures = BBSModClient.getTextures();

        if (slot.lastQuantizedStep == quantizedStep && slot.lastSettingsHash == settingsHash && textures.textures.containsKey(slot.albedoLink))
        {
            slot.lastUsedNanos = now;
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

        uploadPixelsToTexture(textures, slot.albedoLink, slot.albedoScratch);

        if (needNormal && slot.normalScratch != null)
        {
            TextureTweenPbr.blendNormal(normalA, normalB, slot.albedoScratch, slot.normalScratch, progress, settings, seed, coordinates);
            uploadPixelsToTexture(textures, slot.normalLink, slot.normalScratch);
        }
        else
        {
            textures.delete(slot.normalLink);
        }

        if (needSpecular && slot.specularScratch != null)
        {
            TextureTweenPbr.blendSpecular(specularA, specularB, pixelsA, pixelsB, slot.albedoScratch, slot.specularScratch, progress, settings, seed, coordinates);
            uploadPixelsToTexture(textures, slot.specularLink, slot.specularScratch);
        }
        else
        {
            textures.delete(slot.specularLink);
        }

        slot.lastQuantizedStep = quantizedStep;
        slot.lastSettingsHash = settingsHash;
        slot.lastUsedNanos = now;

        return slot.albedoLink;
    }

    private TweenSlot getOrCreateSlot(SlotKey key, long now)
    {
        TweenSlot existing = this.slots.remove(key);

        if (existing != null)
        {
            existing.lastUsedFrame = this.frame;
            this.slots.put(key, existing);
            this.registerRuntimeLinks(existing, key.a(), key.b());
            return existing;
        }

        this.trimSlots(MAX_ENTRIES - 1);

        TweenSlot created = new TweenSlot(this.nextSlotId++);
        created.lastUsedNanos = now;
        created.lastUsedFrame = this.frame;

        this.slots.put(key, created);
        this.registerRuntimeLinks(created, key.a(), key.b());

        return created;
    }

    private void trimSlots(int target)
    {
        Iterator<TweenSlot> iterator = this.slots.values().iterator();
        while (this.slots.size() > target && iterator.hasNext())
        {
            TweenSlot slot = iterator.next();
            if (slot.lastUsedFrame == this.frame) continue;
            iterator.remove();
            this.disposeSlot(slot);
        }
    }

    private void registerRuntimeLinks(TweenSlot slot, Link sourceA, Link sourceB)
    {
        SourcePair pair = new SourcePair(sourceA, sourceB);

        this.sourcesByRuntimeLink.put(slot.albedoLink, pair);
        this.sourcesByRuntimeLink.put(slot.normalLink, pair);
        this.sourcesByRuntimeLink.put(slot.specularLink, pair);
    }

    private void cleanupExpired(long now)
    {
        if (now - this.lastCleanupNanos < 2_000_000_000L)
        {
            return;
        }

        this.lastCleanupNanos = now;
        Iterator<Map.Entry<SlotKey, TweenSlot>> it = this.slots.entrySet().iterator();

        while (it.hasNext())
        {
            TweenSlot slot = it.next().getValue();

            if (slot.lastUsedFrame != this.frame && now - slot.lastUsedNanos > TTL_NANOS)
            {
                it.remove();
                this.disposeSlot(slot);
            }
        }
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

        if (!RenderSystem.isOnRenderThread())
        {
            return;
        }

        Iterator<Map.Entry<SlotKey, TweenSlot>> it = this.slots.entrySet().iterator();

        while (it.hasNext())
        {
            Map.Entry<SlotKey, TweenSlot> entry = it.next();
            SlotKey key = entry.getKey();

            if (TextureTweenPbr.matchesLinkOrCompanion(key.a(), link) || TextureTweenPbr.matchesLinkOrCompanion(key.b(), link))
            {
                TweenSlot slot = entry.getValue();
                it.remove();
                this.disposeSlot(slot);
            }
        }
    }

    public void invalidateAll()
    {
        this.sourceCache.clear();
        this.coordinateCache.clear();

        if (RenderSystem.isOnRenderThread())
        {
            for (TweenSlot slot : this.slots.values())
            {
                this.disposeSlot(slot);
            }
        }
        else
        {
            for (TweenSlot slot : this.slots.values())
            {
                slot.deleteScratch();
            }
        }

        this.slots.clear();
        this.sourcesByRuntimeLink.clear();
        this.retiredSources.clear();
    }

    private void disposeSlot(TweenSlot slot)
    {
        for (Link link : new Link[] {slot.albedoLink, slot.normalLink, slot.specularLink})
        {
            SourcePair pair = this.sourcesByRuntimeLink.remove(link);
            if (pair != null) this.retiredSources.put(link, pair);
        }
        while (this.retiredSources.size() > MAX_RETIRED_LINKS)
        {
            this.retiredSources.remove(this.retiredSources.keySet().iterator().next());
        }
        slot.deleteScratch();

        TextureManager textures = BBSModClient.getTextures();

        if (textures != null && RenderSystem.isOnRenderThread())
        {
            textures.delete(slot.albedoLink);
            textures.delete(slot.normalLink);
            textures.delete(slot.specularLink);
        }
    }

    private static void uploadPixelsToTexture(TextureManager textures, Link link, Pixels pixels)
    {
        int previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        Texture texture = textures.createTexture(link, GL11.GL_NEAREST);

        pixels.rewindBuffer();
        texture.bind();

        try (TextureUploadState ignored = TextureUploadState.push())
        {
            TextureUploadState.ensureSingleLevelParameters();

            if (texture.width == pixels.width && texture.height == pixels.height && texture.isValid())
            {
                GL11.glTexSubImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    0,
                    0,
                    pixels.width,
                    pixels.height,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    pixels.getBuffer()
                );
            }
            else
            {
                texture.setFormat(TextureFormat.RGBA_U8);
                texture.setSize(pixels.width, pixels.height);
                GL11.glTexImage2D(
                    GL11.GL_TEXTURE_2D,
                    0,
                    TextureFormat.RGBA_U8.internal,
                    pixels.width,
                    pixels.height,
                    0,
                    TextureFormat.RGBA_U8.format,
                    TextureFormat.RGBA_U8.type,
                    pixels.getBuffer()
                );
            }
        }

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousBinding);
        pixels.rewindBuffer();
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
