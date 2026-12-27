package mchorse.bbs_mod.graphics.texture.tween;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.keyframes.texture.DissipationActivations;
import mchorse.bbs_mod.utils.keyframes.texture.PoseSnapshot;
import mchorse.bbs_mod.utils.keyframes.texture.SilhouetteWave;
import mchorse.bbs_mod.utils.keyframes.texture.SurfaceTarget;
import mchorse.bbs_mod.utils.keyframes.texture.TextureCoordinates;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;
import mchorse.bbs_mod.utils.keyframes.texture.TextureResult;
import mchorse.bbs_mod.utils.keyframes.texture.TextureSurface;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTransition;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBlender;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenBridge;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbr;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenStyle;
import mchorse.bbs_mod.utils.keyframes.texture.TextureWaveShape;
import mchorse.bbs_mod.utils.keyframes.texture.WaveSilhouette;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.TextureOpacity;

import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Runtime textures: the tweens (of the texture track and of the layers of a Texture Transition) and the mixes of the layers.
 * Adapted from BBSPPP, Copyright (c) 2026 Gbeic, MIT; see licenses/BBSPPP.md. */
public final class TextureTweenManager implements TextureTweenBridge.Evaluator
{
    private static final TextureTweenManager INSTANCE = new TextureTweenManager();

    private final TextureTweenSourceCache sourceCache = new TextureTweenSourceCache();
    private final TextureRuntimeSlots slots = new TextureRuntimeSlots();
    private final TextureFrames frames = new TextureFrames(this.sourceCache, this.slots);
    private final WaveSilhouettes silhouettes = new WaveSilhouettes(this.sourceCache, this.frames);
    private final TextureAverages averages = new TextureAverages(this.sourceCache);
    private final TextureOpacities opacities = new TextureOpacities(this.sourceCache, this.frames, this.slots);
    private final MobGeometries mobs = new MobGeometries();
    private final ModelTextureCoordinateCache coordinateCache = new ModelTextureCoordinateCache(this.mobs);
    private final TextureWaveSpaces spaces = new TextureWaveSpaces(this.mobs);
    private final TextureLayerComposer composer = new TextureLayerComposer(this.sourceCache, this.slots, this.frames);

    public record SourcePair(Link sourceA, Link sourceB)
    {}

    private record SlotKey(Link a, Link b, TextureTweenStyle style, TextureSurface surface, int step)
    {}

    /* What the activations of a dissipation depend on: not the step, which is what changes from frame to frame */
    private record WaveKey(TextureSurface surface, int width, int height, float x, float y, float z, int block, int seed, boolean inwards, TextureWaveShape shape, SilhouetteWave silhouette)
    {}

    private static final int MAX_WAVES = 16;

    private final Map<WaveKey, DissipationActivations> waves = new LinkedHashMap<>(MAX_WAVES, 0.75F, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<WaveKey, DissipationActivations> eldest)
        {
            return this.size() > MAX_WAVES;
        }
    };

    /* One transparent texel: what a transition of a layer leaves or reaches when a side has no image */
    private Pixels nothing;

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
        return this.composer.compose(target, below, this.resolve(layers));
    }

    /** The layers with their transitions made; one that cannot be made shows the nearer of its two images. */
    private List<TextureLayer> resolve(List<TextureLayer> layers)
    {
        List<TextureLayer> resolved = null;

        for (int i = 0; i < layers.size(); i++)
        {
            TextureLayer layer = layers.get(i);

            if (layer.transition() == null)
            {
                continue;
            }

            if (resolved == null)
            {
                resolved = new ArrayList<>(layers);
            }

            Link made = this.transition(layer.transition());

            resolved.set(i, made == null ? layer.nearest() : new TextureLayer(made, layer.opacity(), layer.useBelow()));
        }

        return resolved == null ? layers : resolved;
    }

    /**
     * The texture of the transition of a layer. Unlike a tween of the texture track, a side with no image is transparent.
     *
     * @return {@code null} when it cannot be made (an image that cannot be read, a call off the render thread)
     */
    private Link transition(TextureTransition transition)
    {
        if (!RenderSystem.isOnRenderThread())
        {
            return null;
        }

        Link made = this.side(transition);

        if (transition.into() == null || made == null)
        {
            return made;
        }

        /* On the way from one mode to another: both are made and one fades into the other */
        Link other = this.side(transition.into());

        return other == null ? null : this.composer.compose(null, made, List.of(new TextureLayer(other, transition.mix(), false))).link();
    }

    /** One way of a transition. With no tween it is the image as it is, a transparent texture when there is none. */
    private Link side(TextureTransition transition)
    {
        if (transition.style().mode() != TextureTweenMode.DIRECT_REPLACEMENT)
        {
            return this.generate(transition.from(), transition.to(), transition.step(), transition.style(), transition.surface());
        }

        /* A tween with no mode writes nothing: its texture, of the size of the other image, stays transparent */
        return transition.from() != null ? transition.from() : this.generate(null, transition.to(), 0, transition.style(), null);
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
            /* A source that is itself a runtime texture (a tween under a mix) is followed to what it was made from */
            Link first = this.persistent(pair.sourceA());
            Link second = first == null ? this.persistent(pair.sourceB()) : first;

            if (second != null)
            {
                return second;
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

    private Link persistent(Link link)
    {
        return link != null && isRuntimeLink(link) ? this.recoverPersistentSource(link, null, null) : link;
    }

    /** @return the average of what is seen of an image, packed RGB, or -1 when it cannot be read; one made at run time gives the one of the image it is made from */
    public int getAverageColor(Link link)
    {
        return this.getAverageColor(link, null);
    }

    /** @param faces what shows the image, for the average of what is seen on them, or {@code null} for all of it */
    public int getAverageColor(Link link, PaintedFaces faces)
    {
        Link source = this.persistent(link);

        return source == null ? -1 : this.averages.of(source, faces);
    }

    public Pixels getSourcePixels(Link link)
    {
        return this.sourceCache.getPixels(link);
    }

    /**
     * Makes, or finds made, the texture of one step of a tween.
     *
     * @param a    the image it leaves, or {@code null} for a transparent one
     * @param b    the image it goes to, or {@code null} for a transparent one
     * @param surface what a dissipation crosses, or {@code null} for the plane of the image
     * @return {@code null} when an image cannot be read
     */
    private Link generate(Link a, Link b, int step, TextureTweenStyle style, TextureSurface surface)
    {
        /* The noise of a dissolve follows the images, not the frame they show, or it would jump with every frame */
        int seed = Objects.hash(a, b);

        /* An animated image is tweened with the frame it shows now */
        Link shownA = this.frames.of(a);
        Link shownB = this.frames.of(b);
        Pixels pixelsA = a == null ? this.nothing() : this.pixels(shownA);
        Pixels pixelsB = b == null ? this.nothing() : this.pixels(shownB);

        if (pixelsA == null || pixelsB == null)
        {
            return null;
        }

        int mode = style.mode();
        float progress = step / (float) TextureTransition.STEPS;
        TextureSurface crossed = mode == TextureTweenMode.DISSIPATION ? surface : null;
        SlotKey key = new SlotKey(shownA, shownB, style, crossed, step);
        TextureRuntimeSlots.Slot slot = this.slots.acquire(key, Arrays.asList(shownA, shownB), new SourcePair(a, b));

        if (this.slots.isUploaded(slot))
        {
            return slot.albedoLink;
        }

        int width = Math.max(pixelsA.width, pixelsB.width);
        int height = Math.max(pixelsA.height, pixelsB.height);

        Pixels normalA = this.companion(shownA, "_n");
        Pixels normalB = this.companion(shownB, "_n");
        Pixels specularA = this.companion(shownA, "_s");
        Pixels specularB = this.companion(shownB, "_s");

        boolean needNormal = normalA != null || normalB != null;
        boolean needSpecular = specularA != null
            || specularB != null
            || (style.flash() && style.pbrGlow() && style.pbrGlowStrength() > 0F);

        slot.ensureScratch(width, height, needNormal, needSpecular);

        TextureCoordinates coordinates = mode == TextureTweenMode.DISSIPATION ? this.wave(crossed, width, height, style, seed) : null;

        if (mode == TextureTweenMode.COLOR_BLEND)
        {
            TextureTweenBlender.blendColor(pixelsA, pixelsB, slot.albedoScratch, progress, style);
        }
        else if (mode == TextureTweenMode.PIXEL_DISSOLVE)
        {
            TextureTweenBlender.blendPixelDissolve(pixelsA, pixelsB, slot.albedoScratch, progress, style, seed);
        }
        else if (mode == TextureTweenMode.DISSIPATION)
        {
            TextureTweenBlender.blendDissipation(pixelsA, pixelsB, slot.albedoScratch, progress, style, seed, coordinates);
        }

        if (slot.normalScratch != null)
        {
            TextureTweenPbr.blendNormal(normalA, normalB, slot.albedoScratch, slot.normalScratch, progress, style, seed, coordinates);
        }

        if (slot.specularScratch != null)
        {
            TextureTweenPbr.blendSpecular(specularA, specularB, pixelsA, pixelsB, slot.albedoScratch, slot.specularScratch, progress, style, seed, coordinates);
        }

        this.slots.upload(slot);

        return slot.albedoLink;
    }

    /** The color texels of an image: of its file, or the ones the slot of a runtime texture holds. */
    private Pixels pixels(Link link)
    {
        if (link == null)
        {
            return null;
        }

        if (!isRuntimeLink(link))
        {
            return this.sourceCache.getPixels(link);
        }

        TextureRuntimeSlots.Slot slot = this.slots.of(link);

        return slot == null || !slot.isReady() ? null : slot.albedoScratch;
    }

    private Pixels companion(Link link, String suffix)
    {
        if (link == null)
        {
            return null;
        }

        if (!isRuntimeLink(link))
        {
            return this.sourceCache.getOptionalPixels(TextureTweenPbr.companionLink(link, suffix));
        }

        TextureRuntimeSlots.Slot slot = this.slots.of(link);

        return slot == null ? null : (suffix.equals("_n") ? slot.normalScratch : slot.specularScratch);
    }

    /** The surface a dissipation crosses, with when its wave reaches each texel kept for the next steps. */
    private DissipationActivations wave(TextureSurface surface, int width, int height, TextureTweenStyle style, int seed)
    {
        ModelTextureCoordinateMap map = surface == null || surface.model() == null ? null
            : this.coordinateCache.get(surface.model(), surface.material(), width, height);
        TextureCoordinates modelled = map == null ? null : this.place(map, surface);

        TextureCoordinates placed = surface == null || surface.flat() == null ? modelled
            : new PlaneTextureCoordinates(surface.flat(), surface.toSpace(), width, height);

        /* While a model is not there yet, its wave is not the one it will have */
        TextureSurface known = surface == null || (surface.model() != null && placed == null) ? null : surface;
        WaveKey key = new WaveKey(known, width, height, style.originX(), style.originY(), style.originZ(), style.blockSize(), seed, style.reverse() && style.replace(), style.shape(), style.silhouette());

        return this.waves.computeIfAbsent(key, (k) -> activations(known, placed, style, width, height));
    }

    /** A new wave: over the plane of the image it has the sides of the image, over a surface the ones of the box of that. */
    private static DissipationActivations activations(TextureSurface surface, TextureCoordinates placed, TextureTweenStyle style, int width, int height)
    {
        if (surface == null || surface.isPlane())
        {
            float ratio = width / (float) height;
            float reach = surface == null ? 0F : TextureSurface.planeReach(style, ratio);

            return new DissipationActivations(placed, width, height, reach, ratio, 1F);
        }

        return new DissipationActivations(placed, width, height, surface.reach(), surface.widthRatio(), surface.depthRatio());
    }

    /** The positions of the model in the space of the origin. */
    private TextureCoordinates place(ModelTextureCoordinateMap map, TextureSurface surface)
    {
        return new SpaceCoordinates(map, surface.toSpace(), surface.bones());
    }

    @Override
    public Vector3f originInBox(Form root, List<SurfaceTarget> targets, Vector3f inReplay)
    {
        return this.spaces.originInBox(root, targets, inReplay);
    }

    @Override
    public Map<String, TextureSurface> surfaces(Form root, List<SurfaceTarget> targets, TextureTweenStyle style, PoseSnapshot snapshot)
    {
        return this.spaces.of(root, targets, style, snapshot);
    }

    @Override
    public WaveSilhouette silhouette(Link image)
    {
        return this.silhouettes.of(image);
    }

    /**
     * Which texels of a texture can be seen. A transition gives the ones of its images, so they do not change from one step to the next.
     *
     * @return one for each image it shows, or an empty list when it cannot be told
     */
    public List<TextureOpacity> getOpacities(Link texture)
    {
        return this.opacities.of(texture);
    }

    private Pixels nothing()
    {
        if (this.nothing == null)
        {
            this.nothing = Pixels.fromSize(1, 1);
        }

        return this.nothing;
    }

    public void invalidateLink(Link link)
    {
        if (link == null)
        {
            return;
        }

        this.sourceCache.invalidate(link);
        this.silhouettes.invalidate(link);
        this.opacities.invalidate(link);
        this.averages.invalidate(link);
        this.sourceCache.invalidate(TextureTweenPbr.companionLink(link, "_n"));
        this.sourceCache.invalidate(TextureTweenPbr.companionLink(link, "_s"));
        this.composer.invalidate(link);
        this.frames.invalidate(link);

        if (RenderSystem.isOnRenderThread())
        {
            this.slots.invalidate(link);
        }
    }

    public void invalidateAll()
    {
        this.sourceCache.clear();
        this.coordinateCache.clear();
        this.waves.clear();
        this.spaces.clear();
        this.composer.clear();
        this.frames.clear();
        this.silhouettes.clear();
        this.opacities.clear();
        this.averages.clear();
        this.slots.clear();
    }
}
